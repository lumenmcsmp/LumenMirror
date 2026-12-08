package dev.lumenmc.mirror.client;

import dev.lumenmc.mirror.net.CanEditPayload;
import dev.lumenmc.mirror.net.OpenMarkerPayload;
import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.SavePlaceResultPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Receives what the server sends. There is no key and no command: the screen opens when the player uses the mirror. */
public final class LumenMirrorClient implements ClientModInitializer {
    /** Set by the server just before the list: may this player save places? Reset when the connection ends. */
    static volatile boolean canEdit;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(CanEditPayload.TYPE, (payload, context) -> canEdit = payload.canEdit());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> canEdit = false);
        ClientPlayNetworking.registerGlobalReceiver(OpenMarkerPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (FabricLoader.getInstance().isModLoaded("lumenui")) MirrorScreens.openMarker(context.client(), payload.nonce());
            else if (context.client().player != null) {
                context.client().player.sendOverlayMessage(Component.translatable("lumenmirror.no_lumenui"));
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(SavePlaceResultPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            Minecraft mc = context.client();
            if (FabricLoader.getInstance().isModLoaded("lumenui")) MirrorScreens.onSaveResult(mc, payload);
            else if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(payload.message()));
        }));
        ClientPlayNetworking.registerGlobalReceiver(OpenMirrorPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (FabricLoader.getInstance().isModLoaded("lumenui")) MirrorScreens.open(payload);
            else if (context.client().player != null) {
                context.client().player.sendOverlayMessage(Component.translatable("lumenmirror.no_lumenui"));
            }
        }));
        ClientPlayNetworking.registerGlobalReceiver(TeleportResultPayload.TYPE, (payload, context) -> context.client().execute(() -> {
            Minecraft mc = context.client();
            if (FabricLoader.getInstance().isModLoaded("lumenui")) MirrorScreens.onResult(mc, payload);
            else if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(payload.message()));
        }));
    }
}
