package dev.lumenmc.mirror;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Last teleport per player, in overworld game ticks (they do not advance while the server is off), saved to a file in the world folder
 * so a restart or a relog does not reset the cooldown.
 */
public final class Cooldowns {
    private static final Gson GSON = new Gson();
    private final Path file;
    private final Map<UUID, Long> last = new HashMap<>();

    public Cooldowns(Path file) {
        this.file = file;
        load();
    }

    public synchronized long last(UUID player) {
        return last.getOrDefault(player, -1L);
    }

    public synchronized void set(UUID player, long tick) {
        last.put(player, tick);
        save();
    }

    public synchronized void clear(UUID player) {
        if (last.remove(player) != null) save();
    }

    private void load() {
        try {
            if (!Files.exists(file)) return;
            Map<String, Long> raw = GSON.fromJson(Files.readString(file), new TypeToken<Map<String, Long>>() {}.getType());
            if (raw == null) return;
            raw.forEach((k, v) -> {
                try {
                    if (v != null) last.put(UUID.fromString(k), v);
                } catch (IllegalArgumentException ignored) {
                    // a hand-edited bad key
                }
            });
        } catch (Exception e) {
            LumenMirror.LOGGER.error("Could not read {}, it is kept as a .corrupt copy and cooldowns start empty", file, e);
            last.clear();
            quarantine(file);
        }
    }

    /** Moves an unreadable file aside, so the next save does not overwrite it. */
    public static void quarantine(Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis()));
        } catch (IOException | RuntimeException e) {
            LumenMirror.LOGGER.error("Could not set {} aside", file, e);
        }
    }

    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Map<String, Long> raw = new HashMap<>();
            last.forEach((k, v) -> raw.put(k.toString(), v));
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(raw));
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LumenMirror.LOGGER.error("Could not save {}", file, e);
        }
    }
}
