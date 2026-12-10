package ca.pandaaa.custommobs.custommobs.CustomEffects;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class FireballFanTest {

    @Test
    void theMiddleFireballGoesStraightAndTheOthersStartClearOfIt() {
        // The last two: a ghast above the player.
        for (Vector aim : List.of(new Vector(1, -0.4, 0.3), new Vector(0.2, -3, 0), new Vector(0, -1, 0))) {
            aim.normalize();
            List<Vector> volley = Fireball.fan(aim, 3);
            assertEquals(3, volley.size());
            assertEquals(0, volley.get(1).distance(aim), 1e-9);
            // 5.5 blocks out, neighbours must be more than one fireball (1 block) apart or they hit each other.
            for (int side : new int[] {0, 2})
                assertTrue(volley.get(side).clone().multiply(5.5).distance(volley.get(1).clone().multiply(5.5)) > 1.1);
        }
    }
}
