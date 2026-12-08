package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: what happened to a teleport request. {@code message} is translated by the server; {@code cooldownLeft} in seconds. */
public record TeleportResultPayload(long nonce, boolean ok, String message, int cooldownLeft) implements CustomPacketPayload {
    public static final Type<TeleportResultPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "result_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TeleportResultPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeLong(p.nonce);
                buf.writeBoolean(p.ok);
                buf.writeUtf(p.message, 200);
                buf.writeVarInt(p.cooldownLeft);
            },
            buf -> new TeleportResultPayload(buf.readLong(), buf.readBoolean(), buf.readUtf(200), buf.readVarInt()));

    @Override
    public Type<TeleportResultPayload> type() {
        return TYPE;
    }
}
