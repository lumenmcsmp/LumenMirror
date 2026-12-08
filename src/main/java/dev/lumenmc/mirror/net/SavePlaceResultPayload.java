package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: what happened to a save request. {@code message} is translated by the server. */
public record SavePlaceResultPayload(long nonce, boolean ok, String message) implements CustomPacketPayload {
    public static final Type<SavePlaceResultPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "save_result_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SavePlaceResultPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeLong(p.nonce);
                buf.writeBoolean(p.ok);
                buf.writeUtf(p.message, 200);
            },
            buf -> new SavePlaceResultPayload(buf.readLong(), buf.readBoolean(), buf.readUtf(200)));

    @Override
    public Type<SavePlaceResultPayload> type() {
        return TYPE;
    }
}
