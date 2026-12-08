package dev.lumenmc.mirror.save;

import net.slaycraft.server.api.SlayCraftPlacesApi;
import net.slaycraft.server.panel.Result;

import java.util.concurrent.CompletableFuture;

/**
 * The only class that touches SlayCraft types. It is loaded only when the SlayCraft Server mod is present (see {@link SaveBackends}),
 * so a server without it never resolves these references.
 */
final class SlayCraftBackend implements SavePlaceBackend {
    @Override
    public boolean available() {
        return SlayCraftPlacesApi.get().isPresent();
    }

    @Override
    public CompletableFuture<SaveResult> create(SaveRequest r) {
        var api = SlayCraftPlacesApi.get();
        if (api.isEmpty()) return CompletableFuture.completedFuture(SaveResult.UNAVAILABLE);
        return api.get().createPlace(r.playerUuid(), r.playerName(), r.name(), r.category(), r.note(), r.dimension(),
                r.x(), r.y(), r.z(), r.source(), r.sourceRef()).thenApply(SlayCraftBackend::map);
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
