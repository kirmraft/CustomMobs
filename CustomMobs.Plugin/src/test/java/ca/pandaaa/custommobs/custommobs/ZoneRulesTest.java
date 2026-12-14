package ca.pandaaa.custommobs.custommobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import ca.pandaaa.custommobs.custommobs.ZoneRules.Area;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class ZoneRulesTest {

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
