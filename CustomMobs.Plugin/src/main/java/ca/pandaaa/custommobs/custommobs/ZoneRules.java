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
