package ca.pandaaa.custommobs.custommobs;

import ca.pandaaa.custommobs.CustomMobs;
import ca.pandaaa.custommobs.custommobs.Events.CustomMobCustomEffectEvent;
import ca.pandaaa.custommobs.custommobs.Events.CustomMobSpawnEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

public final class ZonePilot implements Listener {
   private static final String FILE = "test-zones.yml";
   private static final int RADIUS = 36;
   private static final long TICK_NS = 50000000L;
   private static final Times TITLE_TIMES = Times.times(Duration.ofMillis(150L), Duration.ofMillis(2500L), Duration.ofMillis(350L));
   private static final Map<String, String> EFFECTS = Map.ofEntries(
      Map.entry("scheletro_incendiario", "FireAspect"),
      Map.entry("ragno_delle_tenebre", "Charge"),
      Map.entry("mietitore_del_villaggio", "Charge"),
      Map.entry("zombie_campione", "GravityPull"),
      Map.entry("matriarca_ragni", "MobSpawner"),
      Map.entry("re_delle_ossa", "Fireball"),
      Map.entry("piglin_t4", "Miner"),
      Map.entry("piglin_bruto_t4", "Charge"),
      Map.entry("blaze_t4", "Infection"),
      Map.entry("cubo_magma_t4", "Charge"),
      Map.entry("hoglin_t5", "Trampoline"),
      // 14-12 Zona 7 (Mirko): the Sussurrante pulls you in; the Evocatore calls an endermite swarm, the Instabile calls exploding endermites, which blow up on contact.
      Map.entry("enderman_sussurrante", "GravityPull,Infection"),
      Map.entry("enderman_evocatore", "MobSpawner"),
      Map.entry("enderman_evocatore_instabile", "MobSpawner"),
      Map.entry("endermite_esplosivo", "Explosion"),
      Map.entry("shulker_t5", "Fireball"),
      // 16-12 night (Mirko): the Divoratore digs towards the player, nothing else changes.
      Map.entry("enderman_divoratore", "Miner"),
      // 10-12 Nether: annoying, not deadlier. T4/T5 (mini bosses) stay as they were; zombified piglins too, they are neutral.
      Map.entry("piglin_t3", "Infection"),
      Map.entry("piglin_bruto_t3", "Infection"),
      Map.entry("hoglin_t3", "Infection"),
      Map.entry("blaze_t3", "Vanish"),
      Map.entry("scheletro_wither_t3", "Infection")
   );
   private final CustomMobs plugin;
   private final boolean enabled;
   private final boolean ownsNaturalSpawns;
   private final double pierce;
   private final double dragonHit;
   private final double dragonCloud;
   private final String risorse;
   private final String nether;
   private final String end;
   private final NamespacedKey tierKey;
   private final NamespacedKey areaKey;
   private final NamespacedKey packKey;
   private final NamespacedKey healthKey;
   private final NamespacedKey hitKey;
   private final Map<ZoneRules.Area, Map<Integer, ZoneRules.Profile>> profiles = new EnumMap<>(ZoneRules.Area.class);
   private final Map<ZoneRules.Area, Map<EntityType, List<ZoneRules.Choice>>> roster = new EnumMap<>(ZoneRules.Area.class);
   private final Map<ZoneRules.Area, Map<String, Integer>> tiers = new EnumMap<>(ZoneRules.Area.class);
   private final Map<ZoneRules.Area, Map<String, Double>> rosterHealth = new EnumMap<>(ZoneRules.Area.class);
   private final Map<Integer, String> escorts = new HashMap<>();
   private ZoneRules.Pack netherPack;
   private final Map<UUID, Long> nextAttack = new HashMap<>();
   private final Map<UUID, Long> nextPackEffect = new HashMap<>();
   private final Map<UUID, Long> nextMiner = new HashMap<>();
   private final Map<UUID, ZoneRules.Area> shown = new HashMap<>();
   private final Map<UUID, Long> lastTitle = new HashMap<>();

   private ZonePilot(CustomMobs plugin, YamlConfiguration cfg, boolean invalid) {
      this.plugin = plugin;
      this.enabled = cfg.getBoolean("enabled");
      this.ownsNaturalSpawns = this.enabled || invalid;
      this.pierce = cfg.getDouble("protection-pierce", 0.0);
      if (!(this.pierce >= 0.0 && this.pierce <= 1.0)) {
         throw new IllegalArgumentException("protection-pierce must be between 0 and 1");
      }
      // 16-12 (Mirko): the End dragon, same health, harder hits. Never softer than vanilla, so at least 1.
      this.dragonHit = cfg.getDouble("dragon.hit", 1.0);
      this.dragonCloud = cfg.getDouble("dragon.cloud", 1.0);
      if (!(this.dragonHit >= 1.0 && this.dragonCloud >= 1.0)) {
         throw new IllegalArgumentException("dragon.hit and dragon.cloud must be at least 1");
      }
      this.tierKey = new NamespacedKey(plugin, "pilot-tier");
      this.areaKey = new NamespacedKey(plugin, "pilot-area");
      this.packKey = new NamespacedKey(plugin, "pilot-pack");
      this.healthKey = new NamespacedKey(plugin, "pilot-health");
      this.hitKey = new NamespacedKey(plugin, "pilot-hit");
      this.risorse = cfg.getString("worlds.risorse", "world_askety_risorse");
      this.nether = cfg.getString("worlds.nether", "world_askety_nether");
      this.end = cfg.getString("worlds.end", "world_askety_end");
      if (this.enabled) {
         if (Set.of(this.risorse, this.nether, this.end).size() != 3) {
            throw new IllegalArgumentException("Pilot worlds must be distinct");
         } else {
            for (ZoneRules.Area area : ZoneRules.Area.values()) {
               Map<Integer, ZoneRules.Profile> byTier = new HashMap<>();

               for (int tier = 1; tier <= 5; tier++) {
                  if (area.allows(tier)) {
                     List<?> v = cfg.getList("profiles." + area + "." + tier);
                     if (v == null || v.size() != 5 || v.stream().anyMatch(n -> !(n instanceof Number))) {
                        throw new IllegalArgumentException("Missing profile " + area + " T" + tier);
                     }

                     byTier.put(tier, new ZoneRules.Profile(number(v, 0), number(v, 1), number(v, 2), whole(v, 3), whole(v, 4)));
                  }
               }

               this.profiles.put(area, Map.copyOf(byTier));
               ConfigurationSection entries = Objects.requireNonNull(cfg.getConfigurationSection("rosters." + area), "Missing roster " + area);
               Map<EntityType, List<ZoneRules.Choice>> choices = new EnumMap<>(EntityType.class);
               Map<String, Integer> ids = new HashMap<>();

               Map<String, Double> healthById = new HashMap<>();
               for (String id : entries.getKeys(false)) {
                  List<?> v = entries.getList(id);
                  if (v == null || v.size() < 2 || v.size() > 3 || v.stream().anyMatch(n -> !(n instanceof Number))) {
                     throw new IllegalArgumentException("Invalid roster entry " + area + "/" + id);
                  }

                  ZoneRules.Choice choice = new ZoneRules.Choice(id, whole(v, 0), number(v, 1));
                  if (!area.allows(choice.tier())) {
                     throw new IllegalArgumentException("Tier outside area for " + area + "/" + id);
                  }
                  // Optional third value: this mob's own health, instead of its tier's (strength of the tier, not its health).
                  if (v.size() == 3) {
                     double health = number(v, 2);
                     if (!(health > 0.0) || health > 1024.0) {
                        throw new IllegalArgumentException("Invalid roster health " + area + "/" + id);
                     }
                     healthById.put(id, health);
                  }

                  CustomMob mob = plugin.getCustomMobsManager().getCustomMob(id);
                  if (mob == null) {
                     plugin.getLogger().warning("Zone pilot: missing mob definition " + id + " in " + area);
                  } else {
                     choices.computeIfAbsent(mob.getType(), ignored -> new ArrayList<>()).add(choice);
                     ids.put(id, choice.tier());
                  }
               }

               for (Entry<EntityType, List<ZoneRules.Choice>> entry : choices.entrySet()) {
                  if (entry.getValue().stream().mapToDouble(ZoneRules.Choice::chance).sum() > 100.00001) {
                     throw new IllegalArgumentException("Replacement total exceeds 100 in " + area + "/" + entry.getKey());
                  }
               }

               this.roster.put(area, choices);
               this.tiers.put(area, Map.copyOf(ids));
               this.rosterHealth.put(area, Map.copyOf(healthById));
            }

            for (int i = 1; i <= 4; i++) {
               String id = cfg.getString("escorts." + i);
               if (id != null && this.tiers.get(ZoneRules.Area.Z5).getOrDefault(id, 0) == i) {
                  this.escorts.put(i, id);
               }
            }

            ConfigurationSection pack = cfg.getConfigurationSection("nether-pack");
            if (pack != null) {
               this.netherPack = new ZoneRules.Pack(pack.getString("leader", ""), pack.getString("ally", ""), pack.getInt("count"), pack.getDouble("chance"));
               for (String id : List.of(this.netherPack.leader(), this.netherPack.ally())) {
                  if (plugin.getCustomMobsManager().getCustomMob(id) == null) {
                     plugin.getLogger().warning("Zone pilot: missing mob definition " + id + " in nether-pack");
                  }
               }
            }

            plugin.getLogger()
               .info(
                  "Zone pilot active: "
                     + this.risorse
                     + " (5 bands), "
                     + this.nether
                     + ", "
                     + this.end
                     + "; indexed "
                     + this.tiers.values().stream().mapToInt(Map::size).sum()
                     + " roster entries."
               );
         }
      }
   }

   private static double number(List<?> values, int i) {
      return ((Number)values.get(i)).doubleValue();
   }

   private static int whole(List<?> values, int i) {
      double value = number(values, i);
      if (Double.isFinite(value) && value == (double)((int)value)) {
         return (int)value;
      } else {
         throw new IllegalArgumentException("Expected a whole number");
      }
   }

   private static YamlConfiguration read(CustomMobs plugin) throws IOException, InvalidConfigurationException {
      File file = new File(plugin.getDataFolder(), "test-zones.yml");
      YamlConfiguration cfg = new YamlConfiguration();
      if (file.isFile()) {
         cfg.load(file);
      }

      return cfg;
   }

   public static void prepareCatalog(CustomMobs plugin) {
      try {
         YamlConfiguration cfg = read(plugin);
         if (!cfg.getBoolean("enabled")) {
            return;
         }

         String end = cfg.getString("worlds.end", "world_askety_end");
         if (!end.matches("[A-Za-z0-9_./-]+")) {
            throw new IllegalArgumentException("Invalid End world name");
         }

         Path target = plugin.getDataFolder().toPath().resolve("Mobs/enderman_guardiano_t3.yml");
         if (Files.exists(target)) {
            return;
         }

         try (InputStream source = Objects.requireNonNull(plugin.getResource("EndermanPilot/enderman_guardiano_t3.yml"))) {
            Files.createDirectories(target.getParent());
            Files.writeString(target, new String(source.readAllBytes(), StandardCharsets.UTF_8).replace("world_askety_end", end), StandardOpenOption.CREATE_NEW);
         }
      } catch (InvalidConfigurationException | IllegalArgumentException | IOException var9) {
         plugin.getLogger().log(Level.WARNING, "Could not prepare the End pilot mob", (Throwable)var9);
      }
   }

   public static ZonePilot load(CustomMobs plugin) {
      try {
         return new ZonePilot(plugin, read(plugin), false);
      } catch (InvalidConfigurationException | RuntimeException | IOException var2) {
         plugin.getLogger().log(Level.SEVERE, "Invalid test-zones.yml; natural CustomMobs disabled", (Throwable)var2);
         return new ZonePilot(plugin, new YamlConfiguration(), true);
      }
   }

   public ZoneRules.Area area(Location at) {
      if (this.enabled && at.getWorld() != null) {
         World world = at.getWorld();
         String name = world.getName();
         if (name.equals(this.nether)) {
            return ZoneRules.Area.NETHER;
         } else if (name.equals(this.end)) {
            return ZoneRules.Area.END;
         } else if (!name.equals(this.risorse)) {
            return null;
         } else {
            Location centre = world.getWorldBorder().getCenter();
            return ZoneRules.risorse(at.getX(), at.getZ(), centre.getX(), centre.getZ());
         }
      } else {
         return null;
      }
   }

   public boolean ownsNaturalSpawns() {
      return this.ownsNaturalSpawns;
   }

   private List<Integer> nearby(Location at) {
      return at.getWorld().getNearbyEntities(at, 36.0, 14.0, 36.0).stream().filter(e -> e.isValid() && !e.isDead()).map(this::tier).filter(t -> t > 0).toList();
   }

   public ZoneRules.Choice choose(Location at, ZoneRules.Area area, EntityType type) {
      List<ZoneRules.Choice> choices = this.roster.get(area).get(type);
      if (choices == null) {
         return null;
      } else {
         ZoneRules.Choice choice = ZoneRules.pick(choices, ThreadLocalRandom.current().nextDouble(100.0));
         if (choice == null) {
            return null;
         } else {
            Location centre = at.getWorld().getWorldBorder().getCenter();
            if (area == ZoneRules.Area.Z1 && choice.tier() == 2 && Math.max(Math.abs(at.getX() - centre.getX()), Math.abs(at.getZ() - centre.getZ())) < 1050.0) {
               return null;
            } else {
               return ZoneRules.permits(area, this.nearby(at), choice.tier()) ? choice : null;
            }
         }
      }
   }

   private int tier(Entity entity) {
      return (Integer)entity.getPersistentDataContainer().getOrDefault(this.tierKey, PersistentDataType.INTEGER, 0);
   }

   /**
    * 15-12 (Mirko): the zone mob's hit on {@code victim}, raised so that the share protection-pierce of it passes the
    * victim's Protection. A raised shield takes the hit as it is, so shields do not wear faster.
    */
   public double pierced(double damage, Player victim, DamageSource source) {
      if (this.pierce <= 0.0 || victim.isBlocking()) {
         return damage;
      }

      return ZoneRules.piercing(damage, attribute(victim, "armor"), attribute(victim, "armor_toughness"), protection(victim, source.getDamageType()), this.pierce);
   }

   /**
    * Attack a vanilla mob of the type adds at spawn to its type default: the weapon (golden axe, stone sword, golden
    * sword) and, for the wither skeleton, its base raised from 2 to 4 (lab 15-12: vanilla 12 a hit on hard, floor was 9).
    */
   private static final Map<EntityType, Double> VANILLA_WEAPON = Map.of(
      EntityType.PIGLIN_BRUTE, 6.0, EntityType.WITHER_SKELETON, 6.0, EntityType.ZOMBIFIED_PIGLIN, 3.0, EntityType.PIGLIN, 3.0);

   /** 16-12 lab: vanilla melee lands a hit every 21-24 ticks (median 23) on a player standing still. */
   private static final double SWING_TICKS = 23.0;

   /**
    * 16-12 (Mirko, A): ticks between the hits of a mob the interval does not hold back, 0 for the others. A magma cube
    * touches in bursts and jumps off (over a cell once every 17 ticks, median of 20 cells, magma-ritmo*.txt): held back it
    * lost most of its touches (final run 16-12). A skeleton's arrows land every 40 ticks on hard (lab 16-12, vanilla and
    * zone alike: 20 to draw the bow, 20 to wait), so an interval up to 40 keeps the whole hit.
    */
   private static double ownTicks(Entity mob, Entity damager) {
      if (mob instanceof org.bukkit.entity.MagmaCube && damager == mob) {
         return 17.0;
      }
      if (mob.getType() == EntityType.SKELETON && damager instanceof org.bukkit.entity.AbstractArrow) {
         // shortcut: 60 below hard is the vanilla 40-tick wait plus the draw, not measured; measure it if a world leaves hard.
         return mob.getWorld().getDifficulty() == org.bukkit.Difficulty.HARD ? 40.0 : 60.0;
      }
      return 0.0;
   }

   /**
    * 15-12 (Mirko): a zone mob never attacks softer than the vanilla mob of its type, neither a hit nor over time. When its
    * own hit, once every interval, lands less than the vanilla hits in the same time, it fights like the vanilla mob: the
    * vanilla hit, and no zone interval (the next hit comes at the vanilla rhythm). Else its own hit, at least the vanilla one.
    * A shot starts from the damage vanilla gave it; a melee hit from the type's default attack plus the weapon it spawns
    * with, scaled by difficulty like vanilla.
    */
   public double zoneHit(Entity mob, Player victim, EntityDamageByEntityEvent event, ZoneRules.Profile profile, double damage) {
      double vanilla = 0.0;
      if (event.getDamager() != mob) {
         vanilla = event.getDamage();
      } else if (mob instanceof org.bukkit.entity.MagmaCube cube) {
         // A vanilla magma cube hits by its size (size + 2), not by the type default; the zone cube matches the biggest natural
         // one, size 4 (lab 15-12: 2,61 hearts on iron; a size-3 zone cube matched to its own size hit 2,06).
         vanilla = ZoneRules.byDifficulty(Math.max(cube.getSize(), 4) + 2.0, mob.getWorld().getDifficulty());
      } else {
         AttributeInstance attack = mob.getType().hasDefaultAttributes()
            ? mob.getType().getDefaultAttributes().getAttribute((Attribute)Registry.ATTRIBUTE.get(NamespacedKey.minecraft("attack_damage"))) : null;
         if (attack != null) {
            vanilla = ZoneRules.byDifficulty(attack.getBaseValue() + VANILLA_WEAPON.getOrDefault(mob.getType(), 0.0), mob.getWorld().getDifficulty());
         }
      }
      double own = ownTicks(mob, event.getDamager());
      if (own > 0.0) {
         // 16-12 (Mirko, A): every hit lands, each the share own / interval of the profile hit, never under the vanilla hit.
         return Math.max(ZoneRules.shareHit(this.pierced(damage, victim, event.getDamageSource()), own / profile.interval(),
            attribute(victim, "armor"), attribute(victim, "armor_toughness")), vanilla);
      }
      double typical = this.pierced((profile.minDamage() + profile.maxDamage()) / 2.0, victim, event.getDamageSource());
      if (ZoneRules.vanillaRhythm(typical, vanilla, profile.interval(), SWING_TICKS, attribute(victim, "armor"), attribute(victim, "armor_toughness"))) {
         this.nextAttack.remove(mob.getUniqueId());
         return vanilla;
      }
      return Math.max(this.pierced(damage, victim, event.getDamageSource()), vanilla);
   }

   private static double attribute(LivingEntity living, String key) {
      AttributeInstance value = living.getAttribute((Attribute)Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key)));
      return value == null ? 0.0 : value.getValue();
   }

   /** Vanilla protection points against this damage type: 1 a level of Protection, 2 a level of the matching special one. */
   static int protection(Player victim, DamageType type) {
      int points = 0;
      for (org.bukkit.inventory.ItemStack piece : victim.getInventory().getArmorContents()) {
         if (piece == null) {
            continue;
         }
         points += piece.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROTECTION);
         if (org.bukkit.tag.DamageTypeTags.IS_PROJECTILE.isTagged(type)) {
            points += 2 * piece.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROJECTILE_PROTECTION);
         }
         if (org.bukkit.tag.DamageTypeTags.IS_EXPLOSION.isTagged(type)) {
            points += 2 * piece.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BLAST_PROTECTION);
         }
         if (org.bukkit.tag.DamageTypeTags.IS_FIRE.isTagged(type)) {
            points += 2 * piece.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_PROTECTION);
         }
      }
      return points;
   }

   public void decorate(Entity entity, String id) {
      ZoneRules.Area area = this.area(entity.getLocation());
      if (area != null && entity instanceof LivingEntity living) {
         PersistentDataContainer pdc = entity.getPersistentDataContainer();
         int tier = this.tiers.get(area).getOrDefault(id, 0);
         if (area == ZoneRules.Area.Z5 && id.equals("ragnetto_velenoso") && "effect".equals(pdc.get(NamespacedKeys.KEY_ORIGIN, PersistentDataType.STRING))) {
            tier = 1;
         }

         ZoneRules.Profile profile = this.profiles.get(area).get(tier);
         if (profile != null) {
            pdc.set(this.tierKey, PersistentDataType.INTEGER, tier);
            pdc.set(this.areaKey, PersistentDataType.STRING, area.name());
            this.applyHealth(living, this.maxHealth(area, id, profile), true);
            this.scheduleAttack(entity, profile.initialDelay());
         }
      }
   }

   /** The roster's own health for this mob in this area, else its tier's. */
   private double maxHealth(ZoneRules.Area area, String id, ZoneRules.Profile profile) {
      return this.rosterHealth.getOrDefault(area, Map.of()).getOrDefault(id, profile.health());
   }

   private void applyHealth(LivingEntity living, double maxHealth, boolean full) {
      AttributeInstance health = living.getAttribute((Attribute)Registry.ATTRIBUTE.get(NamespacedKey.minecraft("max_health")));
      if (health != null) {
         health.removeModifier(this.healthKey);
         health.addTransientModifier(new AttributeModifier(this.healthKey, maxHealth - health.getBaseValue(), Operation.ADD_NUMBER));
         if (full) {
            living.setHealth(health.getValue());
         } else {
            // A mob saved with the old, higher health keeps it on load unless trimmed to the new max (review 15-12).
            living.setHealth(Math.min(living.getHealth(), health.getValue()));
         }
      }
   }

   @EventHandler
   public void restoreHealth(EntitiesLoadEvent event) {
      if (this.enabled) {
         for (Entity entity : event.getEntities()) {
            if (entity instanceof LivingEntity) {
               LivingEntity living = (LivingEntity)entity;
               this.retier(entity);
               ZoneRules.Profile profile = this.profileOf(entity);
               if (profile != null) {
                  PersistentDataContainer pdc = entity.getPersistentDataContainer();
                  ZoneRules.Area area = ZoneRules.Area.valueOf(pdc.get(this.areaKey, PersistentDataType.STRING));
                  String id = pdc.getOrDefault(NamespacedKeys.KEY_NAME, PersistentDataType.STRING, "");
                  this.applyHealth(living, this.maxHealth(area, id, profile), false);
               }
            }
         }
      }
   }

   /**
    * A mob saved with a tier its area no longer allows takes its roster tier (14-12: Zona 7 lost T3, and shulkers of End
    * cities never despawn). Without this it would never target or hit a player again.
    */
   private void retier(Entity entity) {
      PersistentDataContainer pdc = entity.getPersistentDataContainer();
      String origin = pdc.get(this.areaKey, PersistentDataType.STRING);
      if (origin != null) {
         ZoneRules.Area area = ZoneRules.Area.valueOf(origin);
         Integer tier = this.tiers.get(area).get(pdc.getOrDefault(NamespacedKeys.KEY_NAME, PersistentDataType.STRING, ""));
         if (!area.allows(this.tier(entity)) && tier != null) {
            pdc.set(this.tierKey, PersistentDataType.INTEGER, tier);
         }
      }
   }

   public ZoneRules.Profile profileOf(Entity entity) {
      if (!this.enabled) {
         return null;
      } else {
         String origin = (String)entity.getPersistentDataContainer().get(this.areaKey, PersistentDataType.STRING);
         return origin == null ? null : this.profiles.get(ZoneRules.Area.valueOf(origin)).get(this.tier(entity));
      }
   }

   private void scheduleAttack(Entity mob, int ticks) {
      long now = System.nanoTime();
      if (this.nextAttack.size() > 512) {
         this.nextAttack.values().removeIf(when -> when <= now);
      }

      this.nextAttack.put(mob.getUniqueId(), now + (long)ticks * 50000000L);
   }

   public boolean allowAttack(Entity mob, Player victim, Entity damager) {
      int tier = this.enabled ? this.tier(mob) : 0;
      if (tier == 0) {
         return true;
      } else if (!this.validTarget(mob, victim)) {
         return false;
      } else {
         ZoneRules.Profile profile = this.profileOf(mob);
         if (profile == null || ownTicks(mob, damager) > 0.0) {
            return true;
         } else if (System.nanoTime() < this.nextAttack.getOrDefault(mob.getUniqueId(), Long.MIN_VALUE)) {
            return false;
         } else {
            this.scheduleAttack(mob, profile.interval());
            return true;
         }
      }
   }

   /** First damage of this fireball on this player (the blast after a direct impact is the same hit), from a valid target. */
   public boolean firstHit(Entity mob, Entity ball, Player victim) {
      if (!this.validTarget(mob, victim)) {
         return false;
      }
      PersistentDataContainer pdc = ball.getPersistentDataContainer();
      if (pdc.has(this.hitKey, PersistentDataType.STRING) && pdc.get(this.hitKey, PersistentDataType.STRING).contains(victim.getUniqueId().toString())) {
         return false;
      }
      pdc.set(this.hitKey, PersistentDataType.STRING, pdc.getOrDefault(this.hitKey, PersistentDataType.STRING, "") + victim.getUniqueId() + ",");
      return true;
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void target(EntityTargetLivingEntityEvent event) {
      if (event.getTarget() instanceof Player player && !this.validTarget(event.getEntity(), player)) {
         event.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void effectTarget(CustomMobCustomEffectEvent event) {
      Player target = event.getTarget();
      if (target != null && !this.validTarget(event.getEntity(), target)) {
         event.setCancelled(true);
      }
   }

   private boolean validTarget(Entity mob, Player player) {
      int tier = this.enabled ? this.tier(mob) : 0;
      if (tier == 0) {
         return true;
      } else {
         ZoneRules.Area at = this.area(player.getLocation());
         return at != null && at.allows(tier);
      }
   }

   public boolean keepEffect(Entity mob, String id, String effect) {
      if (this.enabled && this.tier(mob) != 0) {
         ZoneRules.Area current = this.area(mob.getLocation());
         String kept = EFFECTS.get(id);
         // A mob may keep more than one effect: "GravityPull,Infection".
         return current != null && current.allows(this.tier(mob)) && kept != null && java.util.Arrays.asList(kept.split(",")).contains(effect);
      } else {
         return true;
      }
   }

   public boolean allowPackEffect(Entity mob) {
      if (!this.enabled) {
         return true;
      } else {
         String group = (String)mob.getPersistentDataContainer().get(this.packKey, PersistentDataType.STRING);
         if (group == null) {
            return true;
         } else {
            long now = System.nanoTime();
            if (this.nextPackEffect.size() > 128) {
               this.nextPackEffect.values().removeIf(t -> t <= now);
            }

            UUID id = UUID.fromString(group);
            if (this.nextPackEffect.getOrDefault(id, Long.MIN_VALUE) > now) {
               return false;
            } else {
               this.nextPackEffect.put(id, now + 3000000000L);
               return true;
            }
         }
      }
   }

   public boolean allowMining(Entity mob, Block block) {
      if (!"piglin_t4".equals(mob.getPersistentDataContainer().get(NamespacedKeys.KEY_NAME, PersistentDataType.STRING))) {
         return true;
      } else if (!this.enabled) {
         return false;
      } else {
         ZoneRules.Area at = this.area(mob.getLocation());
         if (at != ZoneRules.Area.NETHER || this.tier(mob) != 4) {
            return false;
         } else if (block.getType() == Material.NETHERRACK && this.area(block.getLocation()) == at) {
            long now = System.nanoTime();
            if (this.nextMiner.size() > 128) {
               this.nextMiner.values().removeIf(t -> t <= now);
            }

            UUID id = mob.getUniqueId();
            if (this.nextMiner.getOrDefault(id, Long.MIN_VALUE) > now) {
               return false;
            } else {
               this.nextMiner.put(id, now + 10000000000L);
               return true;
            }
         } else {
            return false;
         }
      }
   }

   public boolean allowSummon(Entity parent, Location destination) {
      if (!this.enabled || this.tier(parent) == 0) {
         return true;
      }
      ZoneRules.Area from = this.area(parent.getLocation());
      if (from == ZoneRules.Area.END) {
         // Summoned endermites have no tier, so nearby() does not see them: cap them by their own origin instead.
         return this.area(destination) == ZoneRules.Area.END && summonedNear(destination) < END_SUMMON_CAP;
      }
      return from == ZoneRules.Area.Z5 && this.area(destination) == ZoneRules.Area.Z5 && this.nearby(destination).size() < 4;
   }

   static final int END_SUMMON_CAP = 8;

   private long summonedNear(Location at) {
      return at.getWorld().getNearbyEntities(at, 24.0, 12.0, 24.0).stream()
         .filter(e -> e.isValid() && !e.isDead())
         .filter(e -> CustomMob.ORIGIN_EFFECT.equals(e.getPersistentDataContainer().get(NamespacedKeys.KEY_ORIGIN, PersistentDataType.STRING)))
         .count();
   }

   public String telemetry(Entity entity) {
      String band = (String)entity.getPersistentDataContainer().get(this.areaKey, PersistentDataType.STRING);
      String group = (String)entity.getPersistentDataContainer().get(this.packKey, PersistentDataType.STRING);
      String origin = (String)entity.getPersistentDataContainer().get(NamespacedKeys.KEY_ORIGIN, PersistentDataType.STRING);
      return " world="
         + entity.getWorld().getName()
         + (band == null ? "" : " zone=" + band + " tier=" + this.tier(entity))
         + (group == null ? "" : " pack=" + group)
         + (origin == null ? "" : " origin=" + origin);
   }

   /** A pack leader born in the Nether near a player may bring allies. They are not in the roster: no tier, no zone profile. */
   @EventHandler
   public void createNetherPack(CustomMobSpawnEvent event) {
      Entity leader = event.getEntity();
      PersistentDataContainer pdc = leader.getPersistentDataContainer();
      if (this.netherPack == null
         || this.area(leader.getLocation()) != ZoneRules.Area.NETHER
         || !this.netherPack.leader().equals(pdc.get(NamespacedKeys.KEY_NAME, PersistentDataType.STRING))
         || !"natural".equals(pdc.get(NamespacedKeys.KEY_ORIGIN, PersistentDataType.STRING))
         || ThreadLocalRandom.current().nextDouble(100.0) >= this.netherPack.chance()) {
         return;
      }

      Location centre = leader.getLocation();
      CustomMob ally = this.plugin.getCustomMobsManager().getCustomMob(this.netherPack.ally());
      if (ally == null
         || centre.getNearbyPlayers(44.0, 24.0, 44.0).stream().noneMatch(p -> p.getGameMode() == GameMode.SURVIVAL)
         || centre.getNearbyEntities(36.0, 14.0, 36.0).stream().anyMatch(e -> e.getPersistentDataContainer().has(this.packKey, PersistentDataType.STRING))) {
         return;
      }

      String group = leader.getUniqueId().toString();
      pdc.set(this.packKey, PersistentDataType.STRING, group);
      for (Location pad : this.safePads(centre, this.netherPack.count(), ZoneRules.Area.NETHER)) {
         if (!((LivingEntity)leader).hasLineOfSight(pad.clone().add(0.0, 1.0, 0.0))) {
            continue; // the other side of a wall, maybe inside a player's shelter
         }

         Entity spawned = ally.spawnCustomMob(pad, "effect");
         if (spawned != null) {
            spawned.getPersistentDataContainer().set(this.packKey, PersistentDataType.STRING, group);
         }
      }
   }

   /** A T3 ghast shoots three fireballs: vanilla decides when and where, two more fly beside it. */
   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void ghastVolley(ProjectileLaunchEvent event) {
      if (!this.enabled || !(event.getEntity() instanceof LargeFireball fireball) || !(fireball.getShooter() instanceof Ghast ghast) || this.tier(ghast) != 3) {
         return;
      }

      Vector aim = fireball.getVelocity();
      if (aim.isZero()) {
         return;
      }

      double speed = aim.length();
      aim.normalize();
      Vector side = ZoneRules.sideways(aim);
      for (int sign : new int[]{-1, 1}) {
         // The shooter is set only after the spawn: the launch event of an extra fireball must not call this again.
         Fireball extra = fireball.getWorld().spawn(fireball.getLocation().add(side.clone().multiply(2.0 * sign)), LargeFireball.class);
         Vector way = aim.clone().add(side.clone().multiply(0.15 * sign)).normalize();
         extra.setDirection(way);
         extra.setVelocity(way.multiply(speed)); // a spawned fireball starts ten times faster than a shot one
         extra.setYield(fireball.getYield());
         extra.setIsIncendiary(fireball.isIncendiary());
         extra.setShooter(ghast);
      }
   }

   /**
    * 16-12 (Mirko: "l'End dragon deve essere stronzo"): in the End zone world the dragon's bite and wings hit dragon.hit
    * times the vanilla hit, then the protection-pierce share like a zone mob; its breath and fireball clouds dragon.cloud
    * times, Protection as vanilla (with the pierce 3 s in the breath would kill through netherite Protection IV).
    */
   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void dragon(EntityDamageByEntityEvent event) {
      if (!this.enabled || !(event.getEntity() instanceof Player victim) || !victim.getWorld().getName().equals(this.end)) {
         return;
      }
      Entity by = event.getDamager() instanceof org.bukkit.entity.ComplexEntityPart part ? part.getParent() : event.getDamager();
      if (by instanceof org.bukkit.entity.EnderDragon) {
         event.setDamage(this.pierced(event.getDamage() * this.dragonHit, victim, event.getDamageSource()));
      } else if (by instanceof org.bukkit.entity.AreaEffectCloud cloud && cloud.getSource() instanceof org.bukkit.entity.EnderDragon) {
         event.setDamage(event.getDamage() * this.dragonCloud);
      }
   }

   /** Blazes of the Nether burn who hits them up close, T4/T5 (mini bosses) excluded. */
   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void blazeThorns(EntityDamageByEntityEvent event) {
      if (this.enabled
         && event.getEntity() instanceof Blaze blaze
         && event.getDamager() instanceof Player player
         && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
         && this.tier(blaze) < 4
         && player.getLocation().distanceSquared(blaze.getLocation()) < 36.0 // powers also hit as ENTITY_ATTACK, from far away
         && this.area(blaze.getLocation()) == ZoneRules.Area.NETHER) {
         // 2 becomes 3 on HARD: thorns scale with the difficulty.
         player.damage(2.0, DamageSource.builder(DamageType.THORNS).withCausingEntity(blaze).withDirectEntity(blaze).build());
      }
   }

   @EventHandler
   public void createPack(CustomMobSpawnEvent event) {
      Entity leader = event.getEntity();
      if (this.area(leader.getLocation()) == ZoneRules.Area.Z5
         && this.tier(leader) >= 4
         && "natural".equals(leader.getPersistentDataContainer().get(NamespacedKeys.KEY_ORIGIN, PersistentDataType.STRING))
         && !leader.getPersistentDataContainer().has(this.packKey, PersistentDataType.STRING)) {
         Location centre = leader.getLocation();
         if (!centre.getNearbyPlayers(44.0, 24.0, 44.0).stream().noneMatch(p -> p.getGameMode() == GameMode.SURVIVAL)) {
            if (this.escorts.size() == 4 && this.nearby(centre).size() == 1) {
               String group = leader.getUniqueId().toString();
               leader.getPersistentDataContainer().set(this.packKey, PersistentDataType.STRING, group);
               List<Integer> wanted = ZoneRules.escorts(this.tier(leader), ThreadLocalRandom.current().nextDouble());
               List<Location> pads = this.safePads(centre, wanted.size(), ZoneRules.Area.Z5);

               for (int i = 0; i < pads.size(); i++) {
                  CustomMob ally = this.plugin.getCustomMobsManager().getCustomMob(this.escorts.get(wanted.get(i)));
                  if (ally != null) {
                     Entity spawned = ally.spawnCustomMob(pads.get(i), "effect");
                     if (spawned != null) {
                        spawned.getPersistentDataContainer().set(this.packKey, PersistentDataType.STRING, group);
                        this.scheduleAttack(spawned, this.profiles.get(ZoneRules.Area.Z5).get(wanted.get(i)).initialDelay() + 11 * (i + 1));
                     }
                  }
               }
            }
         }
      }
   }

   private List<Location> safePads(Location at, int max, ZoneRules.Area area) {
      List<Location> pads = new ArrayList<>();

      for (int[] offset : new int[][]{{5, 0}, {0, 5}, {-5, 0}, {0, -5}, {4, 4}, {-4, -4}, {4, -4}, {-4, 4}}) {
         for (int dy : new int[]{0, 1, -1, 2, -2}) {
            Location p = at.clone().add((double)offset[0], (double)dy, (double)offset[1]).toBlockLocation().add(0.5, 0.0, 0.5);
            World world = p.getWorld();
            if (world.isChunkLoaded(p.getBlockX() >> 4, p.getBlockZ() >> 4) && world.getWorldBorder().isInside(p) && this.area(p) == area) {
               Block feet = p.getBlock();
               Block floor = feet.getRelative(0, -1, 0);
               Block head = feet.getRelative(0, 1, 0);
               if (floor.getType().isSolid() && floor.getType() != Material.MAGMA_BLOCK && feet.getType().isAir() && head.getType().isAir()) {
                  pads.add(p);
                  break;
               }
            }
         }

         if (pads.size() == max) {
            break;
         }
      }

      return pads;
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void move(PlayerMoveEvent e) {
      if (this.enabled && e.hasChangedBlock()) {
         this.display(e.getPlayer(), e.getTo());
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void teleport(PlayerTeleportEvent e) {
      this.later(e.getPlayer());
   }

   @EventHandler
   public void join(PlayerJoinEvent e) {
      this.later(e.getPlayer());
   }

   @EventHandler
   public void respawn(PlayerRespawnEvent e) {
      this.later(e.getPlayer());
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      this.shown.remove(e.getPlayer().getUniqueId());
      this.lastTitle.remove(e.getPlayer().getUniqueId());
   }

   private void later(Player player) {
      if (this.enabled) {
         Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (player.isOnline()) {
               this.display(player, player.getLocation());
            }
         });
      }
   }

   private void display(Player player, Location destination) {
      ZoneRules.Area next = this.area(destination);
      UUID id = player.getUniqueId();
      if (next == null) {
         this.shown.remove(id);
         this.lastTitle.remove(id);
      } else {
         long now = System.currentTimeMillis();
         if (this.shown.get(id) != next && now - this.lastTitle.getOrDefault(id, 0L) >= 900L) {
            this.shown.put(id, next);
            this.lastTitle.put(id, now);
            player.showTitle(Title.title(Component.text(next.title), Component.text(next.subtitle), TITLE_TIMES));
         }
      }
   }
}
