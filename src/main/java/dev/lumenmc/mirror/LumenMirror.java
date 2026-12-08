package dev.lumenmc.mirror;

import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.TeleportRequestPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LumenMirror implements ModInitializer {
    public static final String MODID = "lumenmirror";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    @Override
    public void onInitialize() {
        Config.load();
        PlaceProviders.init();
        ModItems.init();
        PayloadTypeRegistry.clientboundPlay().register(OpenMirrorPayload.TYPE, OpenMirrorPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TeleportResultPayload.TYPE, TeleportResultPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TeleportRequestPayload.TYPE, TeleportRequestPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TeleportRequestPayload.TYPE, (payload, context) ->
                context.server().execute(() -> MirrorService.handleRequest(context.player(), payload.placeId(), payload.nonce())));
        ServerLifecycleEvents.SERVER_STARTING.register(MirrorService::start);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> MirrorService.forget(handler.getPlayer().getUUID()));
    }
}
