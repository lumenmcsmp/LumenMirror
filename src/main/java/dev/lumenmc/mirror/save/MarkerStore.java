package dev.lumenmc.mirror.save;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.lumenmc.mirror.LumenMirror;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The place marker blocks of a world: position to marker, kept in a file in the world folder (world/lumenmirror/markers.json). The block
 * itself is a plain vanilla lodestone; this file is what makes it a marker. Pure Java, no Minecraft types.
 */
public final class MarkerStore {
    private static final Gson GSON = new Gson();

    /** One marker. {@code placeRef} is the stable reference sent to the panel. */
    public record Marker(String dimension, int x, int y, int z, String name, String category, String ownerUuid, String ownerName) {
        public String key() {
            return MarkerStore.key(dimension, x, y, z);
        }

        public String placeRef() {
            return SaveValidator.markerRef(dimension, x, y, z);
        }
    }

    private final Path file;
    private final Map<String, Marker> markers = new LinkedHashMap<>();

    public MarkerStore(Path file) {
        this.file = file;
        load();
    }

    public static String key(String dimension, int x, int y, int z) {
        return dimension + "|" + x + "," + y + "," + z;
    }

    public synchronized Marker get(String dimension, int x, int y, int z) {
        return markers.get(key(dimension, x, y, z));
    }

    public synchronized void put(Marker m) {
        markers.put(m.key(), m);
        save();
    }

    public synchronized Marker remove(String dimension, int x, int y, int z) {
        Marker m = markers.remove(key(dimension, x, y, z));
        if (m != null) save();
        return m;
    }

    public synchronized List<Marker> all() {
        return new ArrayList<>(markers.values());
    }

    public synchronized int size() {
        return markers.size();
    }

    private void load() {
        try {
            if (!Files.exists(file)) return;
            List<Marker> raw = GSON.fromJson(Files.readString(file), new TypeToken<List<Marker>>() {}.getType());
            if (raw == null) return;
            for (Marker m : raw) {
                if (m != null && m.dimension() != null && m.name() != null) markers.put(m.key(), m);
            }
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Could not read {}, it is kept as a .corrupt copy and the marker list starts empty", file, e);
            markers.clear();
            dev.lumenmc.mirror.Cooldowns.quarantine(file);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(new ArrayList<>(markers.values())));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LumenMirror.LOGGER.error("Could not save {}", file, e);
        }
    }
}
