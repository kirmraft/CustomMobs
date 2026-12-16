package ca.pandaaa.custommobs.custommobs.CustomEffects;

import java.util.*;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import ca.pandaaa.custommobs.CustomMobs;
import ca.pandaaa.custommobs.configurations.CustomMobConfiguration;
import ca.pandaaa.custommobs.custommobs.CustomMob;
import ca.pandaaa.custommobs.guis.BasicTypes.IntegerGUI;
import ca.pandaaa.custommobs.guis.EditCustomMobs.CustomEffects.CustomEffectOptionsGUI;
import ca.pandaaa.custommobs.utils.CustomMobsItem;
import ca.pandaaa.custommobs.utils.Utils;
import ca.pandaaa.custommobs.utils.WorldGuard;

/**
 * Allows the mob to see players threw blocks (within a defined radius) and to break blocks to reach
 * the nearby players.
 */
public class Miner extends CustomMobCustomEffect {
    public final static Map<UUID, Miner> activeMiners = new HashMap<>();

    /**
     * Determines the radius (in block(s)) around the CustomMob where it should detect player(s).
     * @minimum 1
     * @maximum 32
     */
    private static final String RADIUS = "custom-effects.miner.radius";
    private int radius;

    public Miner(CustomMobConfiguration mobConfiguration) {
        super(mobConfiguration, CustomEffectType.ALWAYS);
        radius = getCustomEffectOption(RADIUS, Integer.class, 25);
    }

    public List<Player> triggerCustomEffect(Entity entity) {
        if (!(entity instanceof org.bukkit.entity.Mob mob)) return null;

        Player target = getNearestPlayer(mob, radius);
        if (target == null) { idle(mob); return null; }

        if(triggerCustomEffectCancelled(entity, target, this)) { idle(mob); return null; }

        // Another plugin refused this target (EntityTargetEvent cancelled): do not dig towards it anyway.
        if (mob.getTarget() != target && !ca.pandaaa.custommobs.custommobs.TargetRequests.request(mob, target)) {
            idle(mob);
            return null;
        }

        digTowardsTarget(mob, target);
        return null; // Miner does not have a message.
    }

    public ItemStack modifyOption(Player clicker, CustomMob customMob, String option, ClickType clickType) {
        switch (option.toLowerCase()) {
            case "radius": {
                if (clickType.isRightClick()) {
                    radius = 25;
                    setCustomEffectOption(RADIUS, this.radius);
                } else {
                    new IntegerGUI("Radius", false, 1, 32, (value) -> {
                        this.radius = value;
                        setCustomEffectOption(RADIUS, this.radius);
                        new CustomEffectOptionsGUI(customMob, this, getOptionsItems()).openInventory(clicker);
                    }).openInventory(clicker, radius);
                }
                return getCustomEffectOptionItemStack(getRadiusItem(), true);
            }
            default:
                return handleMessageOption(clicker, customMob, option, clickType);
        }
    }

    public ItemStack getCustomEffectItem() {
        CustomMobsItem item = new CustomMobsItem(Material.DIAMOND_PICKAXE);
        item.setName("&7&lMiner");
        String status = this.enabled ? "&a&lOn" : "&c&lOff";
        item.addLore("&eMiner: &f" + status);
        item.addLore("&bType: &f" + Utils.getSentenceCase(this.customEffectType.name()));
        item.addLore("", "&7&o(( Mines blocks to reach players through walls ))");
        item.setCustomEffectPersistentDataContainer(this.getClass().getSimpleName());
        return getCustomEffectItemStack(item, this.getClass().getSimpleName());
    }

    public List<ItemStack> getOptionsItems() {
        List<ItemStack> items = new ArrayList<>();
        items.add(getCustomEffectOptionItemStack(getRadiusItem(), true));
        items.add(getMessageItem().getItem());
        return items;
    }

    private CustomMobsItem getRadiusItem() {
        CustomMobsItem item = new CustomMobsItem(Material.ENDER_PEARL);
        item.setName("&a&lFollow radius");
        item.addLore("&eFollow radius: &f" + radius + " block(s)");
        item.setCustomEffectPersistentDataContainer(this.getClass().getSimpleName() + ".Radius");
        return item;
    }

    /** Same rules as the aggressive goal: registered policy (DENY and weights), within the radius. */
    private Player getNearestPlayer(Mob mob, int radius) {
        java.util.List<Player> candidates = new java.util.ArrayList<>();
        for (Entity nearbyEntity : mob.getNearbyEntities(radius, radius, radius)) {
            if (nearbyEntity instanceof Player player
                    && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE))
                candidates.add(player);
        }
        ca.pandaaa.custommobs.api.MobTargetPolicy policy = ca.pandaaa.custommobs.custommobs.TargetPolicies.current();
        return ca.pandaaa.custommobs.custommobs.TargetSelection.choose(null, candidates,
                player -> player.getLocation().distanceSquared(mob.getLocation()), Double.MAX_VALUE,
                player -> policy.evaluate(mob, player), player -> false, player -> true, false);
    }

    /**
     * First block closing the 2-high corridor (feet and head) on the line from the mob's feet to the target's feet,
     * null when the corridor is open: the mob can then walk to the target, a hole at head height is not enough.
     */
    static Block firstObstruction(Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        double distance = step.length();
        if (distance == 0) return null;
        step.normalize().multiply(0.25);
        // +0.5: the feet cell of a mob standing on a slab or farmland is the one above, never its own floor.
        Location at = from.clone().add(0, 0.5, 0);
        for (double travelled = 0; travelled < distance; travelled += 0.25, at.add(step)) {
            Block head = at.clone().add(0, 1, 0).getBlock();
            if (!head.isPassable()) return head;
            Block feet = at.getBlock();
            if (!feet.isPassable()) return feet;
        }
        return null;
    }

    /** Blocks farther than this from the mob's feet are not dug: the mob walks up to them first. */
    private static final double DIG_REACH = 3.0;
    /** 17-12 (Mirko): a block takes as long as for a player with a diamond pickaxe, never less than 2 s. */
    static final long MIN_DIG_MS = 2000L;
    /** A refused block (protected, container, bedrock) is tried again after this long: one telemetry row, not one per tick. */
    static final long RETRY_MS = 2000L;
    /** A started dig survives this long without the mob in reach (an enderman teleports), then the crack goes. */
    static final long IDLE_MS = 5000L;

    /**
     * Vanilla break time for a player: damage per tick = tool speed / hardness / (30 if the tool harvests the block,
     * 100 if not), broken when it reaches 1. -1 = never (bedrock, barrier: hardness below 0).
     */
    static long digMillis(float hardness, float speed, boolean harvests) {
        if (hardness < 0) return -1;
        if (hardness == 0 || speed <= 0) return MIN_DIG_MS;
        long ticks = (long) Math.ceil(hardness * (harvests ? 30.0 : 100.0) / speed);
        return Math.max(MIN_DIG_MS, ticks * 50L);
    }

    /** Replaced in tests: hardness and tool speed need the server's block registry. */
    static java.util.function.ToLongFunction<Block> digTime = block -> {
        // Made here, once per block: an ItemStack needs the server's registry, so not in a static field.
        org.bukkit.inventory.ItemStack pickaxe = new org.bukkit.inventory.ItemStack(Material.DIAMOND_PICKAXE);
        org.bukkit.block.data.BlockData data = block.getBlockData();
        return digMillis(block.getType().getHardness(), block.getDestroySpeed(pickaxe),
                !data.requiresCorrectToolForDrops() || data.isPreferredTool(pickaxe));
    };

    /** Replaced in tests: the crack players near the block see, 0 = none (the protocol clears it). */
    static Crack crack = (mob, block, progress) -> {
        for (Player player : block.getWorld().getNearbyPlayers(block.getLocation(), 32))
            player.sendBlockDamage(block.getLocation(), progress, mob);
    };

    interface Crack {
        void show(Entity mob, Block block, float progress);
    }

    /** One dig per mob: the block, when it started, how long it takes, and the last time the mob was at it. */
    private static final class Dig {
        final Block block;
        final long start, total;
        long seen;

        Dig(Block block, long start, long total) {
            this.block = block;
            this.start = start;
            this.total = total;
            this.seen = start;
        }
    }

    private final Map<UUID, Dig> digs = new HashMap<>();
    /** When a mob whose block was refused may try again. */
    private final Map<UUID, Long> retry = new HashMap<>();

    /** Replaced in tests: wall-clock time and the mob_griefing/WorldGuard check need a server. */
    static java.util.function.LongSupplier clock = System::currentTimeMillis;
    static java.util.function.Predicate<Block> mayBreak = WorldGuard::canBreakBlock;
    /** Replaced in tests: a block holding data (chest, barrel, shulker, grave, sign, spawner) is never dug, its
     * contents would be lost. Reading the state needs a server. */
    static java.util.function.Predicate<Block> holdsData = block -> block.getState(false) instanceof org.bukkit.block.TileState;
    /** Replaced in tests: the dig is offered to other plugins as the vanilla "mob changes a block" event, so Towny
     * claims, lock and grave plugins can refuse it and CoreProtect logs it. */
    static java.util.function.BiPredicate<org.bukkit.entity.Mob, Block> othersAllow = (mob, block) -> {
        org.bukkit.event.entity.EntityChangeBlockEvent event =
                new org.bukkit.event.entity.EntityChangeBlockEvent(mob, block, Material.AIR.createBlockData());
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    };

    /**
     * Each mob works on one block until its dig time has passed, the crack growing for players nearby. Cheap checks
     * when it starts on a block; the event to other plugins (Towny, CoreProtect) is fired once, when it breaks.
     */
    private void digTowardsTarget(org.bukkit.entity.Mob mob, Player target) {
        long now = clock.getAsLong();
        UUID id = mob.getUniqueId();
        if (digs.size() > 64) digs.values().removeIf(d -> now - d.seen > IDLE_MS); // mobs gone mid-dig
        if (retry.size() > 64) retry.values().removeIf(t -> t <= now);

        Block block = firstObstruction(mob.getLocation(), target.getLocation());
        if (block == null || block.getLocation().add(0.5, 0.5, 0.5).distance(mob.getLocation()) > DIG_REACH) {
            idle(mob);
            return;
        }
        Dig dig = digs.get(id);
        if (dig != null && !dig.block.equals(block)) {
            crack.show(mob, dig.block, 0f);
            digs.remove(id);
            dig = null;
        }
        if (dig == null) {
            if (now < retry.getOrDefault(id, Long.MIN_VALUE)) return;
            // The zone pilot's piglin T4 rule takes a token per call, so it is asked once per block; its refusal is
            // the piglin's own rhythm, not a protected block: no telemetry row.
            CustomMobs plugin = CustomMobs.getPlugin();
            if (plugin != null && plugin.getZonePilot() != null && !plugin.getZonePilot().allowMining(mob, block)) {
                retry.put(id, now + RETRY_MS);
                return;
            }
            long total = breakable(block) ? digTime.applyAsLong(block) : -1;
            if (total < 0) {
                // Unbreakable (bedrock, container, mob_griefing off, WorldGuard): stop here, never dig around it.
                retry.put(id, now + RETRY_MS);
                ca.pandaaa.custommobs.custommobs.Telemetria.scavo(mob, block, false);
                return;
            }
            digs.put(id, dig = new Dig(block, now, total));
        }
        dig.seen = now;
        if (now - dig.start < dig.total) {
            crack.show(mob, block, (float) (now - dig.start) / dig.total);
            return;
        }
        digs.remove(id);
        boolean rotto = othersAllow.test(mob, block);
        ca.pandaaa.custommobs.custommobs.Telemetria.scavo(mob, block, rotto);
        if (rotto)
            block.breakNaturally(); // no tool: drops as vanilla without one (obsidian, ancient debris drop nothing)
        else {
            crack.show(mob, block, 0f);
            retry.put(id, now + RETRY_MS);
        }
    }

    /** No block to dig this round: the dig is kept a while (the mob may come back), then dropped with its crack. */
    private void idle(Entity mob) {
        Dig dig = digs.get(mob.getUniqueId());
        if (dig != null && clock.getAsLong() - dig.seen > IDLE_MS) {
            crack.show(mob, dig.block, 0f);
            digs.remove(mob.getUniqueId());
        }
    }

    private boolean breakable(Block block) {
        if (block == null || block.isEmpty()) return false; // = getType().isAir() (CraftBlock), no registry
        switch (block.getType()) {
            case BEDROCK, BARRIER, END_PORTAL_FRAME -> {
                return false;
            }
            default -> { }
        }
        return !holdsData.test(block) && mayBreak.test(block);
    }

    public int getRadius() {
        return radius;
    }
}