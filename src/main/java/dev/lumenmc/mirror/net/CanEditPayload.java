package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C, sent just before the mirror list: "this player may save places". Its own channel, so a 0.1.0 client (which does not know it)
 * never receives it and keeps working with the unchanged {@code open_v2} list. The server re-checks on every save.
 */
public record CanEditPayload(boolean canEdit) implements CustomPacketPayload {
    public static final Type<CanEditPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "can_edit_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CanEditPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeBoolean(p.canEdit), buf -> new CanEditPayload(buf.readBoolean()));

    @Override
    public Type<CanEditPayload> type() {
        return TYPE;
    }
}
