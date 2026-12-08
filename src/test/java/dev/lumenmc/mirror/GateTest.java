package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GateTest {
    private static Gate.Input ok() {
        return new Gate.Input(true, false, true, false, true, false, Long.MAX_VALUE, 1000, -1, true);
    }

    private static Gate.Input with(Gate.Input i, java.util.function.UnaryOperator<Builder> f) {
        return f.apply(new Builder(i)).build();
    }

    /** Small wither so each test changes one field. */
    private static final class Builder {
        boolean hasMirror, broken, placeKnown, cross, alive, passenger, canPay;
        long combat, now, last;

        Builder(Gate.Input i) {
            hasMirror = i.hasMirror(); broken = i.broken(); placeKnown = i.placeKnown(); cross = i.crossDimension(); alive = i.alive();
            passenger = i.passenger(); canPay = i.canPay(); combat = i.ticksSinceCombat(); now = i.nowTick(); last = i.lastTick();
        }

        Gate.Input build() {
            return new Gate.Input(hasMirror, broken, placeKnown, cross, alive, passenger, combat, now, last, canPay);
        }
    }

    @Test
    void everythingFineIsOk() {
        assertEquals(Gate.Result.OK, Gate.check(new Config(), ok()));
    }

    @Test
    void eachRuleRefuses() {
        Config c = new Config();
        assertEquals(Gate.Result.NO_ITEM, Gate.check(c, with(ok(), b -> { b.hasMirror = false; return b; })));
        assertEquals(Gate.Result.BROKEN, Gate.check(c, with(ok(), b -> { b.broken = true; return b; })));
        assertEquals(Gate.Result.NO_PLACE, Gate.check(c, with(ok(), b -> { b.placeKnown = false; return b; })));
        assertEquals(Gate.Result.DEAD, Gate.check(c, with(ok(), b -> { b.alive = false; return b; })));
        assertEquals(Gate.Result.VEHICLE, Gate.check(c, with(ok(), b -> { b.passenger = true; return b; })));
        assertEquals(Gate.Result.NO_COST, Gate.check(c, with(ok(), b -> { b.canPay = false; return b; })));
        c.enabled = false;
        assertEquals(Gate.Result.DISABLED, Gate.check(c, ok()));
    }

    @Test
    void crossDimensionOnlyWhenAllowed() {
        Config c = new Config();
        Gate.Input cross = with(ok(), b -> { b.cross = true; return b; });
        assertEquals(Gate.Result.OK, Gate.check(c, cross));
        c.allowCrossDimension = false;
        assertEquals(Gate.Result.DIMENSION, Gate.check(c, cross));
    }

    @Test
    void combatBlocksForTheConfiguredSeconds() {
        Config c = new Config();
        c.combatSeconds = 10;
        assertEquals(Gate.Result.COMBAT, Gate.check(c, with(ok(), b -> { b.combat = 199; return b; })));
        assertEquals(Gate.Result.OK, Gate.check(c, with(ok(), b -> { b.combat = 200; return b; })));
        c.combatSeconds = 0;
        assertEquals(Gate.Result.OK, Gate.check(c, with(ok(), b -> { b.combat = 0; return b; })));
    }

    @Test
    void cooldownCountsInTicks() {
        Config c = new Config();
        c.cooldownSeconds = 30;
        assertEquals(Gate.Result.COOLDOWN, Gate.check(c, with(ok(), b -> { b.now = 1000; b.last = 700; return b; })));
        assertEquals(Gate.Result.OK, Gate.check(c, with(ok(), b -> { b.now = 1300; b.last = 700; return b; })));
        assertEquals(30, Gate.secondsLeft(c, 100, 100));
        assertEquals(1, Gate.secondsLeft(c, 699, 100));
        assertEquals(0, Gate.secondsLeft(c, 700, 100));
        assertEquals(0, Gate.secondsLeft(c, 100, -1));
        c.cooldownSeconds = 0;
        assertEquals(0, Gate.secondsLeft(c, 100, 100));
    }

    @Test
    void clockGoingBackwardsNeverLocksLongerThanOneCooldown() {
        Config c = new Config();
        c.cooldownSeconds = 30;
        // lastTick far ahead of now (restored backup / copied cooldowns.json): at most the configured 30 s, not hours
        assertEquals(30, Gate.secondsLeft(c, 1_000, 10_000_000));
        assertEquals(Gate.Result.COOLDOWN, Gate.check(c, with(ok(), b -> { b.now = 1_000; b.last = 10_000_000; return b; })));
    }

    @Test
    void ruleOrderPutsItemBeforePlaceAndCostLast() {
        Config c = new Config();
        Gate.Input all = with(ok(), b -> { b.hasMirror = false; b.placeKnown = false; b.canPay = false; return b; });
        assertEquals(Gate.Result.NO_ITEM, Gate.check(c, all));
    }
}
