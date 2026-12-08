package dev.lumenmc.mirror;

/** What a teleport costs and whether the player can pay it. Free of Minecraft classes so it can be unit tested. */
public final class Cost {
    private Cost() {}

    /** Units for the configured mode: durability points, XP levels, or 0. */
    public static int amount(Config cfg, boolean crossDimension) {
        return switch (cfg.mode()) {
            case DURABILITY -> cfg.durabilityPerTeleport + (crossDimension ? cfg.crossDimensionExtraDurability : 0);
            case XP -> cfg.xpLevelsPerTeleport + (crossDimension ? cfg.crossDimensionExtraXpLevels : 0);
            case NONE -> 0;
        };
    }

    /**
     * @param usesLeft durability points the mirror can still give (0 when broken)
     * @param levels the player's XP levels
     */
    public static boolean canPay(Config cfg, boolean crossDimension, int usesLeft, int levels) {
        int cost = amount(cfg, crossDimension);
        return switch (cfg.mode()) {
            case DURABILITY -> usesLeft >= cost;
            case XP -> levels >= cost;
            case NONE -> true;
        };
    }

    /** Durability points left before the mirror breaks: it breaks when damage reaches max - 1, like an elytra. */
    public static int usesLeft(int damage, int maxDamage) {
        return Math.max(0, maxDamage - 1 - damage);
    }
}
