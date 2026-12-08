package dev.lumenmc.mirror.net;

import net.minecraft.network.FriendlyByteBuf;

/** One line of the mirror list. {@code reason} is already translated by the server and is empty when reachable. */
public record MirrorEntry(String placeId, String name, String category, String dimension, boolean reachable, String reason) {
    public static final int MAX_ENTRIES = 256;

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(placeId, 64);
        buf.writeUtf(name, 48);
        buf.writeUtf(category, 16);
        buf.writeUtf(dimension, 64);
        buf.writeBoolean(reachable);
        buf.writeUtf(reason, 160);
    }

    public static MirrorEntry read(FriendlyByteBuf buf) {
        return new MirrorEntry(buf.readUtf(64), buf.readUtf(48), buf.readUtf(16), buf.readUtf(64), buf.readBoolean(), buf.readUtf(160));
    }
}
