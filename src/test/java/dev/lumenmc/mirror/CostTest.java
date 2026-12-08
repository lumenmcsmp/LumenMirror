package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CostTest {
    @Test
    void durabilityAmountAndCrossExtra() {
        Config c = new Config();
        assertEquals(1, Cost.amount(c, false));
        assertEquals(3, Cost.amount(c, true));
    }

    @Test
    void xpAmountAndNone() {
        Config c = new Config();
        c.costMode = "xp";
        assertEquals(3, Cost.amount(c, false));
        assertEquals(6, Cost.amount(c, true));
        c.costMode = "none";
        assertEquals(0, Cost.amount(c, true));
        assertTrue(Cost.canPay(c, true, 0, 0));
    }

    @Test
    void canPayChecksTheRightResource() {
        Config c = new Config();
        assertTrue(Cost.canPay(c, false, 1, 0));
        assertFalse(Cost.canPay(c, false, 0, 99));
        assertFalse(Cost.canPay(c, true, 2, 99));
        assertTrue(Cost.canPay(c, true, 3, 0));
        c.costMode = "xp";
        assertFalse(Cost.canPay(c, false, 64, 2));
        assertTrue(Cost.canPay(c, false, 0, 3));
    }

    @Test
    void usesLeftBreaksOneBeforeMax() {
        assertEquals(63, Cost.usesLeft(0, 64));
        assertEquals(1, Cost.usesLeft(62, 64));
        assertEquals(0, Cost.usesLeft(63, 64));
        assertEquals(0, Cost.usesLeft(64, 64));
    }

    @Test
    void unknownModeFallsBackToDurabilityAndFixClamps() {
        Config c = new Config();
        c.costMode = "banana";
        c.cooldownSeconds = -4;
        c.durabilityPerTeleport = 9999;
        c.fix();
        assertEquals("durability", c.costMode);
        assertEquals(0, c.cooldownSeconds);
        assertEquals(60, c.durabilityPerTeleport);
    }
}
