package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: "ask the admin for the name and category of the marker they are placing". The spot is remembered by the server. */
public record OpenMarkerPayload(long nonce) implements CustomPacketPayload {
    public static final Type<OpenMarkerPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "open_marker_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMarkerPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeLong(p.nonce), buf -> new OpenMarkerPayload(buf.readLong()));

    @Override
    public Type<OpenMarkerPayload> type() {
        return TYPE;
    }
}
