package dev.lumenmc.mirror;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** config/lumenmirror.json. Read when the server starts. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config INSTANCE = new Config();

    /** What a teleport costs. */
    public enum CostMode {
        DURABILITY, XP, NONE;

        public static CostMode parse(String s) {
            if (s == null) return DURABILITY;
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "xp" -> XP;
                case "none" -> NONE;
                default -> DURABILITY;
            };
        }
    }

    /** Master switch. */
    public boolean enabled = true;
    /** "durability" (the mirror wears out and ends up broken until repaired in an anvil), "xp" (player levels) or "none". */
    public String costMode = "durability";
    /** Durability points one teleport uses (the mirror has 64). */
    public int durabilityPerTeleport = 1;
    /** Extra durability points when the destination is in another dimension. */
    public int crossDimensionExtraDurability = 2;
    /** XP levels one teleport costs in "xp" mode. */
    public int xpLevelsPerTeleport = 3;
    /** Extra XP levels when the destination is in another dimension. */
    public int crossDimensionExtraXpLevels = 3;
    /** Allow teleports between dimensions. */
    public boolean allowCrossDimension = true;
    /** Seconds a player waits between two teleports (0 = none). Persisted, so a restart does not reset it. */
    public int cooldownSeconds = 30;
    /** Seconds after hurting or being hurt by a mob during which the mirror refuses (0 = never refuses). */
    public int combatSeconds = 10;
    /** Blocks around the saved spot searched for safe ground. */
    public int safeSearchRadius = 3;
    /** Show "Save this place" in the mirror screen to operators (needs the SlayCraft Server mod with writes configured). */
    public boolean saveButtonEnabled = true;
    /** Allow operators to place and name the Place Marker item (needs the SlayCraft Server mod with writes configured). */
    public boolean placeMarkerEnabled = true;

    public CostMode mode() {
        return CostMode.parse(costMode);
    }

    /** Loads (and rewrites, so new options show up) the config file; falls back to defaults when it is unreadable. */
    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("lumenmirror.json");
        Config c = null;
        try {
            if (Files.exists(path)) c = GSON.fromJson(Files.readString(path), Config.class);
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Bad config {}, using defaults", path, e);
        }
        if (c == null) c = new Config();
        c.fix();
        INSTANCE = c;
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(c));
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Could not save {}", path, e);
        }
    }

    /** Repairs values a hand edit can break. */
    public void fix() {
        costMode = mode().name().toLowerCase(Locale.ROOT);
        durabilityPerTeleport = clamp(durabilityPerTeleport, 0, 60);
        crossDimensionExtraDurability = clamp(crossDimensionExtraDurability, 0, 60);
        xpLevelsPerTeleport = clamp(xpLevelsPerTeleport, 0, 100);
        crossDimensionExtraXpLevels = clamp(crossDimensionExtraXpLevels, 0, 100);
        cooldownSeconds = clamp(cooldownSeconds, 0, 86400);
        combatSeconds = clamp(combatSeconds, 0, 600);
        safeSearchRadius = clamp(safeSearchRadius, 0, 8);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
