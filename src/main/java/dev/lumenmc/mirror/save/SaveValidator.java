package dev.lumenmc.mirror.save;

import java.util.Set;

/** Pure validation of what a player typed. The server runs it on every save, whatever the client already checked. */
public final class SaveValidator {
    /** The panel's limit (LumenMC places API), counted like it does: in Java chars, so an emoji counts as two. */
    public static final int NAME_MAX = 60;
    public static final int NOTE_MAX = 300;
    public static final Set<String> CATEGORIES = Set.of("base", "otro");
    public static final Set<String> DIMENSIONS = Set.of("minecraft:overworld", "minecraft:the_nether");
    public static final int MIN_Y = -64;
    public static final int MAX_Y = 320;
    public static final int MAX_XZ = 30_000_000;

    private SaveValidator() {}

    /** A checked input: the name trimmed, the note trimmed or null. {@code error} is a lang key, null when valid. */
    public record Checked(String name, String category, String note, String error) {
        public boolean ok() {
            return error == null;
        }
    }

    public static Checked check(String name, String category, String note) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > NAME_MAX || hasControl(n)) {
            return new Checked(null, null, null, "lumenmirror.save.bad_name");
        }
        String c = category == null ? "" : category.strip().toLowerCase(java.util.Locale.ROOT);
        if (!CATEGORIES.contains(c)) return new Checked(null, null, null, "lumenmirror.save.bad_category");
        String t = note == null ? "" : note.strip();
        if (t.codePointCount(0, t.length()) > NOTE_MAX || hasControl(t.replace("\n", ""))) {
            return new Checked(null, null, null, "lumenmirror.save.bad_note");
        }
        return new Checked(n, c, t.isEmpty() ? null : t, null);
    }

    public static boolean dimensionAllowed(String dimension) {
        return dimension != null && DIMENSIONS.contains(dimension);
    }

    public static boolean positionAllowed(int x, int y, int z) {
        return Math.abs(x) <= MAX_XZ && Math.abs(z) <= MAX_XZ && y >= MIN_Y && y <= MAX_Y;
    }

    /** Stable reference of a marker block, so placing it again updates the same place instead of creating another. */
    public static String markerRef(String dimension, int x, int y, int z) {
        return dimension + ":" + x + "," + y + "," + z;
    }

    private static boolean hasControl(String s) {
        return s.codePoints().anyMatch(Character::isISOControl);
    }
}
