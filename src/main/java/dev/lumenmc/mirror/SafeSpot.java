package dev.lumenmc.mirror;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Looks for a safe place to land around a saved position. The terrain check is injected, so this is unit tested without a world. */
public final class SafeSpot {
    private SafeSpot() {}

    /** True when a player can stand with their feet in block (x, y, z): solid safe floor below, free feet and head. */
    public interface Terrain {
        boolean canStand(int x, int y, int z);
    }

    public record Pos(int x, int y, int z) {}

    /**
     * Tries the saved spot first, then columns closer to it before farther ones; in each column the saved height first, then
     * alternating below and above it up to {@code vertical} blocks.
     */
    public static Optional<Pos> find(Terrain t, int x, int y, int z, int radius, int vertical, int minY, int maxY) {
        List<int[]> cols = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) cols.add(new int[]{dx, dz});
        }
        cols.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        for (int[] c : cols) {
            for (int step = 0; step <= vertical * 2; step++) {
                int dy = step == 0 ? 0 : (step % 2 == 1 ? -((step + 1) / 2) : step / 2);
                int yy = y + dy;
                if (yy < minY || yy > maxY) continue;
                if (t.canStand(x + c[0], yy, z + c[1])) return Optional.of(new Pos(x + c[0], yy, z + c[1]));
            }
        }
        return Optional.empty();
    }
}
