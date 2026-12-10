package ca.pandaaa.custommobs.custommobs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import ca.pandaaa.custommobs.custommobs.ZoneRules.Area;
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
    void aPackThatMakesNoSenseIsRefused() {
        assertEquals(2, new ZoneRules.Pack("piglin_t3", "piglin_t2", 2, 70).count());
        // A leader that calls itself would spawn packs of packs.
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t3", 2, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "", 2, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t2", 5, 70));
        assertThrows(IllegalArgumentException.class, () -> new ZoneRules.Pack("piglin_t3", "piglin_t2", 2, Double.NaN));
    }
}
