package dev.lumenmc.mirror;

import java.util.Locale;

/** The rules for a teleport, free of Minecraft classes so they can be unit tested. The server fills {@link Input} itself. */
public final class Gate {
    private Gate() {}

    public enum Result {
        OK, DISABLED, DEAD, NO_ITEM, BROKEN, NO_PLACE, VEHICLE, DIMENSION, COMBAT, COOLDOWN, NO_COST, NO_SPOT, RATE_LIMIT, FAILED;

        public String langKey() {
            return "lumenmirror.denied." + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * @param hasMirror a valid mirror is in a hand right now
     * @param broken the mirror is broken (only matters in durability mode, the caller decides)
     * @param placeKnown the place id exists and has mirror = true
     * @param crossDimension the destination is in another dimension than the player
     * @param alive the player is alive, not a spectator and still connected
     * @param passenger the player is riding something
     * @param ticksSinceCombat ticks since the player last hurt or was hurt by a mob; {@link Long#MAX_VALUE} when never
     * @param lastTick game tick of the previous teleport, or a negative number when there was none
     * @param canPay the cost can be paid
     */
    public record Input(boolean hasMirror, boolean broken, boolean placeKnown, boolean crossDimension, boolean alive,
                        boolean passenger, long ticksSinceCombat, long nowTick, long lastTick, boolean canPay) {}

    /** The first rule that refuses, or OK. */
    public static Result check(Config cfg, Input in) {
        if (!cfg.enabled) return Result.DISABLED;
        if (!in.alive()) return Result.DEAD;
        if (!in.hasMirror()) return Result.NO_ITEM;
        if (in.broken()) return Result.BROKEN;
        if (!in.placeKnown()) return Result.NO_PLACE;
        if (in.passenger()) return Result.VEHICLE;
        if (in.crossDimension() && !cfg.allowCrossDimension) return Result.DIMENSION;
        if (cfg.combatSeconds > 0 && in.ticksSinceCombat() < cfg.combatSeconds * 20L) return Result.COMBAT;
        if (secondsLeft(cfg, in.nowTick(), in.lastTick()) > 0) return Result.COOLDOWN;
        if (!in.canPay()) return Result.NO_COST;
        return Result.OK;
    }

    /** Whole seconds still to wait (0 when ready). */
    public static int secondsLeft(Config cfg, long nowTick, long lastTick) {
        if (cfg.cooldownSeconds <= 0 || lastTick < 0) return 0;
        long max = cfg.cooldownSeconds * 20L;
        // never more than one full cooldown: if the clock went backwards (a restored backup, a copied cooldowns.json) lastTick can be
        // ahead of now and would lock the player for as long as the difference
        long left = Math.min(lastTick + max - nowTick, max);
        return left <= 0 ? 0 : (int) ((left + 19) / 20);
    }
}
