package dev.lumenmc.mirror;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** config/lumenmirror.json. Read when the server starts and by {@code /lumen mirror reload}. A file that cannot be read is never rewritten. */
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
    /**
     * Use the panel: its saved places (or the local places file), the list, "Save this place" and the Place Marker. Off (the default,
     * also for config files written before the option existed): using the mirror takes the player straight to their respawn point.
     */
    public boolean panelConnection = false;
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
    /** Only operators (level 2) may save places and place or remove markers. Off: any player may. Changing a saved place stays operator only. */
    public boolean savingOpsOnly = false;
    /** Show "Save this place" in the mirror screen (needs the LumenMC Server mod with writes configured). */
    public boolean saveButtonEnabled = true;
    /** Allow placing and naming the Place Marker item (needs the LumenMC Server mod with writes configured). */
    public boolean placeMarkerEnabled = true;

    public CostMode mode() {
        return CostMode.parse(costMode);
    }

    /** Startup load. An unreadable file gives the defaults and is left on disk as it is. */
    public static void load() {
        if (!reload(path())) INSTANCE = new Config();
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumenmirror.json");
    }

    /**
     * Reads the file into {@link #INSTANCE} and rewrites it, so new options show up. When the file cannot be read nothing changes
     * (neither the file nor the running config) and it returns false.
     */
    public static boolean reload(Path path) {
        Config c = read(path);
        if (c == null) return false;
        INSTANCE = c;
        write(path, c);
        return true;
    }

    /** Turns the panel connection on or off, keeping the rest of the file. False (and nothing changes) when the file cannot be read or written. */
    public static boolean setPanelConnection(Path path, boolean on) {
        Config c = read(path);
        if (c == null) return false;
        c.panelConnection = on;
        if (!write(path, c)) return false;
        INSTANCE = c;
        return true;
    }

    /** The file's config (defaults when there is no file or it is empty), or null when it cannot be read. */
    private static Config read(Path path) {
        try {
            Config c = Files.exists(path) ? GSON.fromJson(Files.readString(path), Config.class) : null;
            if (c == null) c = new Config();
            c.fix();
            return c;
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Bad config {}: the file is left as it is", path, e);
            return null;
        }
    }

    private static boolean write(Path path, Config c) {
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(c));
            return true;
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Could not save {}", path, e);
            return false;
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
