package dev.lumenmc.mirror;

import java.util.List;
import java.util.Locale;

/**
 * A saved place the mirror can take a player to. Immutable.
 *
 * @param id stable id, 1 to 64 characters of letters, digits and {@code _ - . :}
 * @param name name shown in the list
 * @param category one of {@link #CATEGORIES}; anything else is shown as "otro"
 * @param dimension dimension id such as {@code minecraft:overworld}
 * @param mirror true when the mirror may list and teleport to it
 */
public record Place(String id, String name, String category, String dimension, double x, double y, double z, boolean mirror) {
    public static final List<String> CATEGORIES = List.of("base", "granja", "proyecto", "otro");

    public static boolean validId(String id) {
        return id != null && id.length() >= 1 && id.length() <= 64 && id.matches("[A-Za-z0-9_.:\\-]+");
    }

    /** The category folded into one of the four known ones. */
    public static String normalizeCategory(String c) {
        if (c == null) return "otro";
        String s = c.trim().toLowerCase(Locale.ROOT);
        return CATEGORIES.contains(s) ? s : "otro";
    }

    /** A copy with a trimmed, length-limited name and a known category, or null when the id or dimension is unusable. */
    public Place sanitized() {
        if (!validId(id) || dimension == null || dimension.isBlank() || dimension.trim().length() > 64) return null;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        String n = name == null || name.isBlank() ? id : name.trim();
        if (n.length() > 48) n = n.substring(0, 48);
        return new Place(id, n, normalizeCategory(category), dimension.trim(), x, y, z, mirror);
    }
}
