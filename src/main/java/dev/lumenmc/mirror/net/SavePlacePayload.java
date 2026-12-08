package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S: "save the place where I stand". Only what the player typed travels; dimension and position come from the server's own view of the
 * player. Also used for the marker block dialog ({@code kind} "marker"): then the spot is the one the server remembered.
 */
public record SavePlacePayload(String kind, String name, String category, String note, long nonce) implements CustomPacketPayload {
    public static final String HERE = "here";
    public static final String MARKER = "marker";
    public static final Type<SavePlacePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "save_place_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SavePlacePayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUtf(p.kind, 8);
                buf.writeUtf(p.name, 256);
                buf.writeUtf(p.category, 16);
                buf.writeUtf(p.note, 1200);
                buf.writeLong(p.nonce);
            },
            buf -> new SavePlacePayload(buf.readUtf(8), buf.readUtf(256), buf.readUtf(16), buf.readUtf(1200), buf.readLong()));

    @Override
    public Type<SavePlacePayload> type() {
        return TYPE;
    }
}
