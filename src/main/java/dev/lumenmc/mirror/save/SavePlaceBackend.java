package dev.lumenmc.mirror.save;

import java.util.concurrent.CompletableFuture;

/**
 * Where saved places go. The real one is an adapter over the SlayCraft places API ({@link SlayCraftBackend}); tests plug a fake.
 * The returned future may complete on any thread: callers hop back to the server thread before touching the game.
 */
public interface SavePlaceBackend {
    /** Is the write path there at all (the other mod is loaded and initialized)? */
    boolean available();

    CompletableFuture<SaveResult> create(SaveRequest request);
}
