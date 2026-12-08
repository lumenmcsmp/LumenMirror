package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: "take me to this place". Only the id travels; the server looks up the coordinates and the cost itself. */
public record TeleportRequestPayload(String placeId, long nonce) implements CustomPacketPayload {
    public static final Type<TeleportRequestPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "teleport_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeleportRequestPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.placeId, 64);
                buf.writeLong(p.nonce);
            },
            buf -> new TeleportRequestPayload(buf.readUtf(64), buf.readLong()));

    @Override
    public Type<TeleportRequestPayload> type() {
        return TYPE;
    }
}
