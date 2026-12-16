package ca.pandaaa.custommobs.custommobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import ca.pandaaa.custommobs.custommobs.ZoneRules.Area;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class ZoneRulesTest {

    /** Expected hearts from cuori_livellati.py (15-12): a T5 hit of 21.7 with 40% passing Protection. */
    @Test
    void aShareOfTheHitPassesProtectionButArmourStillCounts() {
        double neth = ZoneRules.piercing(21.7, 20, 12, 16, 0.4);
        assertEquals(5.0, ZoneRules.afterArmor(neth, 20, 12) * (1 - 16 / 25.0), 0.02);
        double dia = ZoneRules.piercing(21.7, 20, 8, 8, 0.4);
        assertEquals(7.32, ZoneRules.afterArmor(dia, 20, 8) * (1 - 8 / 25.0), 0.02);
        assertEquals(21.7, ZoneRules.piercing(21.7, 15, 0, 0, 0.4), 1e-9);
        assertEquals(21.7, ZoneRules.piercing(21.7, 20, 12, 16, 0.0), 1e-9);
    }

    @Test
    void vanillaFloorScalesWithDifficultyLikeVanilla() {
        assertEquals(4.5, ZoneRules.byDifficulty(3, org.bukkit.Difficulty.HARD), 1e-9);
        assertEquals(3.0, ZoneRules.byDifficulty(3, org.bukkit.Difficulty.NORMAL), 1e-9);
        assertEquals(2.5, ZoneRules.byDifficulty(3, org.bukkit.Difficulty.EASY), 1e-9);
        assertEquals(1.0, ZoneRules.byDifficulty(1, org.bukkit.Difficulty.EASY), 1e-9);
        assertEquals(0.0, ZoneRules.byDifficulty(3, org.bukkit.Difficulty.PEACEFUL), 1e-9);
    }

    @Test
    void aMobThatSwingsHalfAsOftenLandsTwoVanillaHitsThroughTheArmour() {
        double raw = ZoneRules.scaledHit(19.5, 2, 20, 12);
        assertEquals(2 * ZoneRules.afterArmor(19.5, 20, 12), ZoneRules.afterArmor(raw, 20, 12), 0.01);
        assertTrue(raw < 39.0, "armour stops less of a big hit, so the raw hit is under twice");
        assertEquals(4.5, ZoneRules.scaledHit(4.5, 1, 15, 0), 1e-9);
    }

    @Test
    void aMobWhoseHitsLandLessThanVanillaOverTimeFightsLikeVanilla() {
        // Nether T3 brute (9.9-12.5 every 38 ticks) against the vanilla brute (19.5 on hard, every 20 ticks), iron armour.
        assertTrue(ZoneRules.vanillaRhythm(11.2, 19.5, 38, 20, 15, 0));
        // A strong tier hit against a weak vanilla mob keeps its own rhythm.
        assertFalse(ZoneRules.vanillaRhythm(30.0, 4.5, 38, 20, 15, 0));
        // Same hit, same interval: vanilla needs a stronger hit to win; a magma cube touches twice as often.
        assertFalse(ZoneRules.vanillaRhythm(6.0, 5.0, 20, 20, 15, 0));
        assertTrue(ZoneRules.vanillaRhythm(6.0, 5.0, 20, 10, 15, 0));
        assertFalse(ZoneRules.vanillaRhythm(6.0, 0.0, 40, 20, 15, 0), "no vanilla attack, nothing to match");
    }

    @Test
    void theRhythmIsTheIntervalAsItLands() {
        // 16-12 evening: 36-39 ticks open on the 40-tick try, 40/23 vanilla swings.
        // Nether T3 piglin (mean 18.9) every 39 ticks in iron keeps its own hit (measured 114 hearts in 30 s, above vanilla).
        assertFalse(ZoneRules.vanillaRhythm(18.9, 12.0, 39, 23, 15, 0));
        assertFalse(ZoneRules.vanillaRhythm(21.8, 12.0, 39, 23, 20, 12));
        // Tier 2 zombie (5.7-7.2 every 36) against the vanilla zombie (4.5) in iron: landed every 42 ticks, so vanilla.
        assertTrue(ZoneRules.vanillaRhythm(6.45, 4.5, 36, 23, 15, 0));
        // An interval of 15 opens on the 20-tick try: under one vanilla swing ratio stays 1, the vanilla hit itself.
        assertFalse(ZoneRules.vanillaRhythm(6.0, 5.0, 15, 23, 15, 0));
    }

    @Test
    void aMobNotHeldBackHitsItsShareEachTime() {
        // 16-12 (Mirko, A): a magma cube landing every 17 ticks with an interval of 39 lands 17/39 of the hit each time.
        double raw = ZoneRules.shareHit(10.0, 17.0 / 39.0, 15, 0);
        assertEquals(ZoneRules.afterArmor(10.0, 15, 0) * 17.0 / 39.0, ZoneRules.afterArmor(raw, 15, 0), 0.01);
        assertTrue(raw < 10.0);
        assertEquals(10.0, ZoneRules.shareHit(10.0, 1.0, 15, 0), 1e-9, "no share above the whole hit");
        assertEquals(10.0, ZoneRules.shareHit(10.0, 0.0, 15, 0), 1e-9);
    }

    @Test
    void netherKeepsAtMostTwoSpecialMobsTogether() {
        assertTrue(ZoneRules.permits(Area.NETHER, List.of(), 5));
        assertTrue(ZoneRules.permits(Area.NETHER, List.of(4), 3));
        assertFalse(ZoneRules.permits(Area.NETHER, List.of(3, 3), 3));
        assertFalse(ZoneRules.permits(Area.NETHER, List.of(5), 3));
        assertFalse(ZoneRules.permits(Area.NETHER, List.of(), 2));
    }

    @Test
    void endHasOnlyT4AndT5UpToThreeTogetherNeverTwoT5() {
        assertFalse(ZoneRules.permits(Area.END, List.of(), 3));
        assertTrue(ZoneRules.permits(Area.END, List.of(4, 4), 4));
        assertTrue(ZoneRules.permits(Area.END, List.of(4, 4), 5));
        assertFalse(ZoneRules.permits(Area.END, List.of(4, 4, 4), 4));
        assertFalse(ZoneRules.permits(Area.END, List.of(5), 5));
        assertTrue(ZoneRules.permits(Area.END, List.of(5), 4));
    }

    @Test
    void sideFireballsStartBesideTheMiddleOneEvenStraightDown() {
        for (Vector aim : List.of(new Vector(1, -0.4, 0.3), new Vector(0.001, -3, 0), new Vector(0, -1, 0))) {
            Vector side = ZoneRules.sideways(aim);
            assertEquals(1, side.length(), 1e-9);
            assertEquals(0, side.dot(aim), 1e-9);
        }
    }

    @Test
    void aPackThatMakesNoSenseIsRefused() {
        assertEquals(2, new ZoneRules.Pack("piglin_t3", "piglin_t2", 2, 70).count());
        // A leader that calls itself would spawn packs of packs.
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t3", 2, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "", 2, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t2", 5, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t2", 2, Double.NaN));
    }
}
