package ca.pandaaa.custommobs.custommobs;

import java.util.List;
import org.bukkit.util.Vector;

public final class ZoneRules {
   private ZoneRules() {
   }

   public static ZoneRules.Area risorse(double x, double z, double centreX, double centreZ) {
      double distance = Math.max(Math.abs(x - centreX), Math.abs(z - centreZ));
      if (distance < 1500.0) {
         return ZoneRules.Area.Z1;
      } else if (distance < 2800.0) {
         return ZoneRules.Area.Z2;
      } else if (distance < 4200.0) {
         return ZoneRules.Area.Z3;
      } else {
         return distance < 5800.0 ? ZoneRules.Area.Z4 : ZoneRules.Area.Z5;
      }
   }

   public static ZoneRules.Choice pick(List<ZoneRules.Choice> choices, double roll) {
      if (!(roll < 0.0) && roll < 100.0) {
         for (ZoneRules.Choice choice : choices) {
            roll -= choice.chance();
            if (roll < 0.0) {
               return choice;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static boolean permits(ZoneRules.Area area, List<Integer> nearby, int tier) {
      if (!area.allows(tier)) {
         return false;
      } else if (nearby.isEmpty()) {
         return true;
      } else {
         return switch (area) {
            case Z1, Z2, Z4 -> false;
            case Z3 -> tier == 3 && nearby.size() == 1 && nearby.getFirst() == 3;
            // Zona 7: up to 3 special mobs together, never two T5.
            case END -> nearby.size() < 3 && (tier == 4 || !nearby.contains(5));
            case Z5 -> nearby.size() < 4 && (tier < 4 || nearby.stream().noneMatch(t -> t >= 4));
            case NETHER -> tier < 5 && nearby.size() == 1 && nearby.getFirst() < 5;
         };
      }
   }

   public static List<Integer> escorts(int leader, double roll) {
      return leader == 5 && roll < 0.12 ? List.of(1, 2, 3, 4) : List.of(1, 2, 3);
   }

   public static enum Area {
      Z1("Zona 1", "Area Reclute · T1–T2", 1, 2),
      Z2("Zona 2", "Attento, qui trovi mob T3 · Diamante consigliato", 3, 3),
      Z3("Zona 3", "Mob T3–T4 · Élite nelle deviazioni", 3, 4),
      Z4("Zona 4", "Alta pericolosità · Mob T4–T5", 4, 5),
      Z5("Zona 5", "Pericolo estremo · Gruppi T1–T5 fino a 5", 1, 5),
      NETHER("Zona 6", "Diamante Protezione IV minimo · Mob T3–T5", 3, 5),
      // 14-12 Mirko: Zona 7 only T4 and T5.
      END("Zona 7", "Netherite Protezione IV minimo · Mob T4–T5", 4, 5);

      public final String title;
      public final String subtitle;
      private final int minTier;
      private final int maxTier;

      private Area(String title, String subtitle, int minTier, int maxTier) {
         this.title = title;
         this.subtitle = subtitle;
         this.minTier = minTier;
         this.maxTier = maxTier;
      }

      public boolean allows(int tier) {
         return tier >= this.minTier && tier <= this.maxTier;
      }
   }

   /** Unit vector at a right angle to {@code direction}, level with the ground. */
   static Vector sideways(Vector direction) {
      Vector side = direction.getCrossProduct(new Vector(0, 1, 0));
      return side.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : side.normalize();
   }

   /** Mob that may be born with allies: chance in %, at most 4 allies. */
   public static record Pack(String leader, String ally, int count, double chance) {
      public Pack {
         if (leader.isEmpty() || ally.isEmpty() || leader.equals(ally) || count < 1 || count > 4 || !(chance > 0.0) || chance > 100.0) {
            throw new IllegalArgumentException("Invalid nether-pack");
         }
      }
   }

   /**
    * 15-12 (Mirko): a share {@code pierce} of a zone mob's hit passes the victim's Protection, so armour sets land
    * closer together (Protection IV takes 64%, II only 32%). Returns the raw damage that, through vanilla armour and the
    * full Protection, lands as {@code damage} would with that share ignoring Protection. Armour itself still counts.
    */
   public static double piercing(double damage, double armor, double toughness, int epf, double pierce) {
      double protection = 1.0 - Math.min(epf, 20) / 25.0;
      if (!(damage > 0.0) || !(pierce > 0.0) || protection >= 1.0) {
         return damage;
      }

      double wanted = afterArmor(damage, armor, toughness) * ((1.0 - Math.min(pierce, 1.0)) * protection + Math.min(pierce, 1.0)) / protection;
      return rawFor(wanted, damage, armor, toughness);
   }

   /**
    * 15-12 (Mirko): the raw hit that lands, through the armour, as {@code times} vanilla hits of {@code damage}. A zone mob
    * that swings once every {@code times} vanilla swings hits that much harder, so it never does less than vanilla.
    */
   public static double scaledHit(double damage, double times, double armor, double toughness) {
      return damage > 0.0 && times > 1.0 ? rawFor(afterArmor(damage, armor, toughness) * times, damage, armor, toughness) : damage;
   }

   /**
    * 15-12 (Mirko: one doubled brute hit, 15 hearts, is out of proportion): true when the zone mob, hitting {@code typical}
    * once every {@code interval} ticks, lands less than the vanilla mob hitting {@code vanilla} every {@code swingTicks}.
    * Then it fights like the vanilla mob instead: vanilla hit, vanilla rhythm.
    * 16-12 evening: the interval as it lands. A mob tries a hit every 20 ticks, so the interval opens on the next try:
    * 36-39 land every 40 ticks (final run: zombie_corrotto at 36 every 42, piglin_t3 at 39 every 40). The real 36/23 left
    * zombie_corrotto under vanilla; whole swings (2) made the Nether T3, measured above vanilla, fall back to it.
    */
   public static boolean vanillaRhythm(double typical, double vanilla, int interval, double swingTicks, double armor, double toughness) {
      return vanilla > 0.0 && scaledHit(vanilla, Math.ceil(interval / 20.0) * 20.0 / swingTicks, armor, toughness) > typical;
   }

   /**
    * 16-12 (Mirko, A): the raw hit that lands, through the armour, as {@code share} of {@code damage} landing. A mob not held
    * back between hits (magma cube, arrows) hits more often than its interval, so each hit lands that much less.
    */
   public static double shareHit(double damage, double share, double armor, double toughness) {
      return damage > 0.0 && share > 0.0 && share < 1.0 ? rawFor(afterArmor(damage, armor, toughness) * share, damage, armor, toughness) : damage;
   }

   /** The raw hit that lands as {@code wanted} after the armour, searched from {@code from} up. */
   private static double rawFor(double wanted, double from, double armor, double toughness) {
      double low = 0.0;
      double high = from;
      while (afterArmor(high, armor, toughness) < wanted && high < 10000.0) {
         high *= 2.0;
      }

      // afterArmor grows with the damage, so halving the gap finds the raw hit.
      for (int i = 0; i < 60; i++) {
         double mid = (low + high) / 2.0;
         if (afterArmor(mid, armor, toughness) < wanted) {
            low = mid;
         } else {
            high = mid;
         }
      }

      return high;
   }

   /** Vanilla mob hit on a player for this difficulty (peaceful 0, easy half plus one but never more, hard one and a half). */
   public static double byDifficulty(double damage, org.bukkit.Difficulty difficulty) {
      return switch (difficulty) {
         case PEACEFUL -> 0.0;
         case EASY -> Math.min(damage / 2.0 + 1.0, damage);
         case NORMAL -> damage;
         case HARD -> damage * 1.5;
      };
   }

   /** Vanilla armour step: armour points minus the hit's share, between a fifth of the armour and 20. */
   static double afterArmor(double damage, double armor, double toughness) {
      double points = Math.min(20.0, Math.max(armor / 5.0, armor - 4.0 * damage / (toughness + 8.0)));
      return damage * (1.0 - points / 25.0);
   }

   public static record Choice(String id, int tier, double chance) {
      public Choice(String id, int tier, double chance) {
         if (id.matches("[a-z0-9_]+") && tier >= 1 && tier <= 5 && Double.isFinite(chance) && !(chance <= 0.0) && !(chance > 100.0)) {
            this.id = id;
            this.tier = tier;
            this.chance = chance;
         } else {
            throw new IllegalArgumentException("Invalid mob choice: " + id);
         }
      }
   }

   public static record Profile(double health, double minDamage, double maxDamage, int interval, int initialDelay) {
      public Profile(double health, double minDamage, double maxDamage, int interval, int initialDelay) {
         if (Double.isFinite(health)
            && !(health <= 0.0)
            && !(health > 1024.0)
            && Double.isFinite(minDamage)
            && Double.isFinite(maxDamage)
            && !(minDamage < 0.0)
            && !(maxDamage < minDamage)
            && !(maxDamage > 100.0)
            && interval >= 1
            && interval <= 600
            && initialDelay >= 0
            && initialDelay <= 600) {
            this.health = health;
            this.minDamage = minDamage;
            this.maxDamage = maxDamage;
            this.interval = interval;
            this.initialDelay = initialDelay;
         } else {
            throw new IllegalArgumentException("Invalid combat profile");
         }
      }
   }
}
