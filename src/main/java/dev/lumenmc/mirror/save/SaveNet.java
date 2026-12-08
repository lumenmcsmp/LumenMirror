package dev.lumenmc.mirror.save;

import dev.lumenmc.mirror.MirrorService;
import dev.lumenmc.mirror.net.SavePlacePayload;
import dev.lumenmc.mirror.net.SavePlaceResultPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Network entry point of the save feature: rate limit, replay check, then the service, then the answer. */
public final class SaveNet {
    private static final dev.lumenmc.mirror.RateLimiter LIMITER = new dev.lumenmc.mirror.RateLimiter(5, 200);
    private static final Map<UUID, Long> LAST_NONCE = new HashMap<>();

    private SaveNet() {}

    public static void forget(UUID id) {
        LIMITER.forget(id);
        synchronized (LAST_NONCE) {
            LAST_NONCE.remove(id);
        }
    }

    public static void handle(ServerPlayer p, SavePlacePayload req) {
        long tick = p.level().getServer().overworld().getGameTime();
        if (!LIMITER.allow(p.getUUID(), tick)) return;
        boolean marker = SavePlacePayload.MARKER.equals(req.kind());
        if (!marker) {
            if (!SavePlacePayload.HERE.equals(req.kind())) return;
            synchronized (LAST_NONCE) {
                Long prev = LAST_NONCE.get(p.getUUID());
                if (prev != null && req.nonce() <= prev) return;
                LAST_NONCE.put(p.getUUID(), req.nonce());
            }
        }
        var future = marker ? MarkerService.confirm(p, req.name(), req.category(), req.note(), req.nonce())
                : SaveService.saveHere(p, req.name(), req.category(), req.note());
        future.thenAccept(o -> {
            reply(p, req.nonce(), o);
            if (!marker && o.ok() && !MirrorService.heldMirror(p).isEmpty()) MirrorService.open(p);
        });
    }

    /** Tells the client the outcome (a result packet when it can take it, else an action bar line). */
    public static void reply(ServerPlayer p, long nonce, Outcome o) {
        if (ServerPlayNetworking.canSend(p, SavePlaceResultPayload.TYPE)) {
            ServerPlayNetworking.send(p, new SavePlaceResultPayload(nonce, o.ok(), o.message()));
        } else {
            p.sendSystemMessage(Component.literal(o.message()), true);
        }
    }
}
