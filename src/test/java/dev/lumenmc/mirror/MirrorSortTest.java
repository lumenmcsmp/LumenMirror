package dev.lumenmc.mirror;

import dev.lumenmc.mirror.client.MirrorSort;
import dev.lumenmc.mirror.net.MirrorEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MirrorSortTest {
    private static MirrorEntry e(String id, String name, String cat, String dim, boolean ok) {
        return new MirrorEntry(id, name, cat, dim, ok, "");
    }

    private final List<MirrorEntry> all = List.of(
            e("1", "Zeta", "base", "minecraft:the_nether", true),
            e("2", "alfa", "granja", "minecraft:overworld", false),
            e("3", "Beta", "otro", "minecraft:the_end", true),
            e("4", "Gamma", "proyecto", "mod:space", true));

    private List<String> ids(java.util.Comparator<MirrorEntry> c) {
        return all.stream().sorted(c).map(MirrorEntry::placeId).toList();
    }

    @Test
    void orders() {
        assertEquals(List.of("2", "3", "4", "1"), ids(MirrorSort.byName()), "case-insensitive A-Z");
        assertEquals(List.of("1", "4", "3", "2"), ids(MirrorSort.byNameDescending()));
        assertEquals(List.of("1", "2", "4", "3"), ids(MirrorSort.byCategory()));
        assertEquals(List.of("2", "1", "3", "4"), ids(MirrorSort.byDimension()), "overworld, nether, end, others");
        assertEquals(List.of("3", "4", "1", "2"), ids(MirrorSort.reachableFirst()));
        assertEquals(List.of("4", "1", "2", "3"), ids(MirrorSort.favoritesFirst(x -> x.placeId().equals("1") || x.placeId().equals("4"))));
    }

    @Test
    void dimensionFilter() {
        assertEquals(List.of("2"), all.stream().filter(x -> MirrorSort.inDimension(x, "overworld")).map(MirrorEntry::placeId).toList());
        assertEquals(List.of("4"), all.stream().filter(x -> MirrorSort.inDimension(x, "other")).map(MirrorEntry::placeId).toList());
    }
}
