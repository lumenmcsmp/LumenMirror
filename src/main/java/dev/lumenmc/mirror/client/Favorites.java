package dev.lumenmc.mirror.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The places this player starred in the mirror list. Kept on the client (config/lumenmirror-favorites.json), by place id. */
public final class Favorites {
    private static final Gson GSON = new Gson();
    private static Set<String> ids;

    private Favorites() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lumenmirror-favorites.json");
    }

    public static synchronized boolean has(String placeId) {
        return load().contains(placeId);
    }

    /** Stars or unstars; returns the new state. */
    public static synchronized boolean toggle(String placeId) {
        Set<String> s = load();
        boolean now = !s.remove(placeId);
        if (now) s.add(placeId);
        save();
        return now;
    }

    private static Set<String> load() {
        if (ids != null) return ids;
        ids = new LinkedHashSet<>();
        try {
            if (Files.exists(file())) {
                List<String> read = GSON.fromJson(Files.readString(file()), new TypeToken<List<String>>() {}.getType());
                if (read != null) for (String s : read) if (s != null) ids.add(s);
            }
        } catch (IOException | RuntimeException ignored) {
            // an unreadable file just means no favorites yet
        }
        return ids;
    }

    private static void save() {
        try {
            Files.writeString(file(), GSON.toJson(new ArrayList<>(ids)));
        } catch (IOException ignored) {
            // favorites are a convenience; losing them is not worth an error
        }
    }
}
