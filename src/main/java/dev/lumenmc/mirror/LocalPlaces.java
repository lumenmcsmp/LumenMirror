package dev.lumenmc.mirror;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Fallback provider: config/lumenmirror-places.json, a list of
 * {@code {"id","name","category","dimension","x","y","z","mirror"}}. Re-read when the file changes, so an admin can edit it live.
 */
public final class LocalPlaces implements PlaceProvider {
    private static final Gson GSON = new Gson();
    private final Path file;
    private long stamp = Long.MIN_VALUE;
    private List<Place> cache = List.of();

    public LocalPlaces(Path file) {
        this.file = file;
    }

    @Override
    public String name() {
        return "local file " + file.getFileName();
    }

    @Override
    public synchronized List<Place> list() {
        refresh();
        return cache;
    }

    @Override
    public Optional<Place> get(String id) {
        for (Place p : list()) if (p.id().equals(id)) return Optional.of(p);
        return Optional.empty();
    }

    /** Creates the file with an empty list the first time, so admins find it. */
    public void ensureFile() {
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, "[]\n");
            }
        } catch (IOException e) {
            LumenMirror.LOGGER.error("Could not create {}", file, e);
        }
    }

    private void refresh() {
        long now;
        try {
            now = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : -1;
        } catch (IOException e) {
            return;
        }
        if (now == stamp) return;
        stamp = now;
        cache = now < 0 ? List.of() : parse(file);
    }

    static List<Place> parse(Path file) {
        try {
            return parse(Files.readString(file));
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Bad places file {}", file, e);
            return List.of();
        }
    }

    /** Accepts a bare array or {"places": [...]}; entries that are unusable are skipped. */
    static List<Place> parse(String json) {
        JsonElement root = JsonParser.parseString(json);
        JsonArray arr = root.isJsonArray() ? root.getAsJsonArray()
                : root.isJsonObject() && root.getAsJsonObject().has("places") ? root.getAsJsonObject().getAsJsonArray("places") : new JsonArray();
        List<Place> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                Place p = new Place(str(o, "id"), str(o, "name"), str(o, "category"),
                        o.has("dimension") ? str(o, "dimension") : "minecraft:overworld",
                        num(o, "x"), num(o, "y"), num(o, "z"), o.has("mirror") && o.get("mirror").getAsBoolean()).sanitized();
                if (p != null && seen.add(p.id())) out.add(p);
            } catch (RuntimeException ex) {
                LumenMirror.LOGGER.warn("Skipping a bad place entry: {}", e);
            }
        }
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    private static double num(JsonObject o, String k) {
        return o.get(k).getAsDouble();
    }
}
