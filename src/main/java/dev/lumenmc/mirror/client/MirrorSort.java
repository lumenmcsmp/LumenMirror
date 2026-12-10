package dev.lumenmc.mirror.client;

import dev.lumenmc.mirror.net.MirrorEntry;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Pure ordering and filtering rules of the mirror list (no Minecraft classes, unit tested). */
public final class MirrorSort {
    /** Categories in the order they are listed, the rest after them. */
    public static final List<String> CATEGORIES = List.of("base", "granja", "proyecto", "otro");
    private static final List<String> DIMENSIONS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

    private MirrorSort() {}

    private static String name(MirrorEntry e) {
        return e.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static int categoryRank(MirrorEntry e) {
        int i = CATEGORIES.indexOf(e.category());
        return i < 0 ? CATEGORIES.size() : i;
    }

    private static int dimensionRank(MirrorEntry e) {
        int i = DIMENSIONS.indexOf(e.dimension());
        return i < 0 ? DIMENSIONS.size() : i;
    }

    public static Comparator<MirrorEntry> byName() {
        return Comparator.comparing(MirrorSort::name);
    }

    public static Comparator<MirrorEntry> byNameDescending() {
        return byName().reversed();
    }

    public static Comparator<MirrorEntry> byCategory() {
        return Comparator.comparingInt(MirrorSort::categoryRank).thenComparing(byName());
    }

    public static Comparator<MirrorEntry> byDimension() {
        return Comparator.comparingInt(MirrorSort::dimensionRank).thenComparing(byName());
    }

    /** Reachable places first, then by name. */
    public static Comparator<MirrorEntry> reachableFirst() {
        return Comparator.comparing((MirrorEntry e) -> !e.reachable()).thenComparing(byName());
    }

    /** Starred places first, then by name. */
    public static Comparator<MirrorEntry> favoritesFirst(Predicate<MirrorEntry> starred) {
        return Comparator.comparing((MirrorEntry e) -> !starred.test(e)).thenComparing(byName());
    }

    /** Dimension filter value: "overworld", "the_nether", "the_end" or "other" (any dimension a mod added). */
    public static boolean inDimension(MirrorEntry e, String which) {
        return switch (which) {
            case "overworld" -> e.dimension().equals("minecraft:overworld");
            case "the_nether" -> e.dimension().equals("minecraft:the_nether");
            case "the_end" -> e.dimension().equals("minecraft:the_end");
            default -> !DIMENSIONS.contains(e.dimension());
        };
    }
}
