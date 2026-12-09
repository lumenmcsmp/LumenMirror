package dev.lumenmc.mirror;

import dev.lumenmc.mirror.net.CanEditPayload;
import dev.lumenmc.mirror.net.OpenMarkerPayload;
import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.SavePlacePayload;
import dev.lumenmc.mirror.net.SavePlaceResultPayload;
import dev.lumenmc.mirror.save.MarkerService;
import dev.lumenmc.mirror.save.SaveBackends;
import dev.lumenmc.mirror.save.SaveNet;
import dev.lumenmc.mirror.net.TeleportRequestPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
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
        ItemUse.register();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> MirrorCommand.register(dispatcher));
        SaveBackends.init();
        PayloadTypeRegistry.clientboundPlay().register(OpenMirrorPayload.TYPE, OpenMirrorPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(TeleportResultPayload.TYPE, TeleportResultPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TeleportRequestPayload.TYPE, TeleportRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CanEditPayload.TYPE, CanEditPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenMarkerPayload.TYPE, OpenMarkerPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SavePlaceResultPayload.TYPE, SavePlaceResultPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SavePlacePayload.TYPE, SavePlacePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SavePlacePayload.TYPE, (payload, context) ->
                context.server().execute(() -> SaveNet.handle(context.player(), payload)));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) ->
                !(player instanceof net.minecraft.server.level.ServerPlayer sp && level instanceof net.minecraft.server.level.ServerLevel sl)
                        || MarkerService.onBreak(sp, sl, pos, state));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 200 == 0) MarkerService.cleanup(server);
        });
        ServerPlayNetworking.registerGlobalReceiver(TeleportRequestPayload.TYPE, (payload, context) ->
                context.server().execute(() -> MirrorService.handleRequest(context.player(), payload.placeId(), payload.nonce())));
        ServerLifecycleEvents.SERVER_STARTING.register(MirrorService::start);
        ServerLifecycleEvents.SERVER_STARTING.register(MarkerService::start);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> MirrorService.showCooldown(handler.getPlayer()));
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> MirrorService.showCooldown(player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            MirrorService.forget(handler.getPlayer().getUUID());
            SaveNet.forget(handler.getPlayer().getUUID());
            MarkerService.forget(handler.getPlayer().getUUID());
        });
    }
}
