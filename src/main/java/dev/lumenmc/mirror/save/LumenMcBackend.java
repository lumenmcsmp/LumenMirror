package dev.lumenmc.mirror.save;

import dev.lumenmc.server.api.LumenMCPlacesApi;
import dev.lumenmc.server.panel.Result;

import java.util.concurrent.CompletableFuture;

/**
 * The only class that touches LumenMC Server types. It is loaded only when the LumenMC Server mod is present (see {@link SaveBackends}),
 * so a server without it never resolves these references.
 */
final class LumenMcBackend implements SavePlaceBackend {
    @Override
    public boolean available() {
        return LumenMCPlacesApi.get().isPresent();
    }

    @Override
    public CompletableFuture<SaveResult> create(SaveRequest r) {
        var api = LumenMCPlacesApi.get();
        if (api.isEmpty()) return CompletableFuture.completedFuture(SaveResult.UNAVAILABLE);
        return api.get().createPlace(r.playerUuid(), r.playerName(), r.name(), r.category(), r.note(), r.dimension(),
                r.x(), r.y(), r.z(), r.source(), r.sourceRef()).thenApply(LumenMcBackend::map);
    }

    static SaveResult map(Result r) {
        if (r == null) return SaveResult.UNAVAILABLE;
        try {
            return SaveResult.valueOf(r.name());
        } catch (IllegalArgumentException e) {
            return SaveResult.UNAVAILABLE;
        }
    }
}
