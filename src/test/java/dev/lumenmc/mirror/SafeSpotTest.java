package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class SafeSpotTest {
    @Test
    void usesTheSavedSpotWhenSafe() {
        Optional<SafeSpot.Pos> p = SafeSpot.find((x, y, z) -> y == 64, 10, 64, 10, 3, 4, 0, 255);
        assertEquals(new SafeSpot.Pos(10, 64, 10), p.orElseThrow());
    }

    @Test
    void prefersCloserColumnsThenLowerHeights() {
        // ground at y 62 everywhere: the saved column is found by going down two
        Optional<SafeSpot.Pos> p = SafeSpot.find((x, y, z) -> y == 62, 0, 64, 0, 3, 4, 0, 255);
        assertEquals(new SafeSpot.Pos(0, 62, 0), p.orElseThrow());
        // only one column is safe, three blocks east
        p = SafeSpot.find((x, y, z) -> x == 3 && z == 0 && y == 64, 0, 64, 0, 3, 4, 0, 255);
        assertEquals(new SafeSpot.Pos(3, 64, 0), p.orElseThrow());
    }

    @Test
    void nothingSafeInRangeGivesEmpty() {
        assertTrue(SafeSpot.find((x, y, z) -> false, 0, 64, 0, 3, 4, 0, 255).isEmpty());
        assertTrue(SafeSpot.find((x, y, z) -> x == 9, 0, 64, 0, 3, 4, 0, 255).isEmpty());
        assertTrue(SafeSpot.find((x, y, z) -> y == 80, 0, 64, 0, 3, 4, 0, 255).isEmpty());
    }

    @Test
    void respectsWorldHeightLimits() {
        assertTrue(SafeSpot.find((x, y, z) -> y == 3, 0, 5, 0, 1, 4, 4, 255).isEmpty());
    }
}
