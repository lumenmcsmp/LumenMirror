package dev.lumenmc.mirror.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C: "open the mirror screen". The costs and the cooldown are informative; the server checks everything again when the
 * player asks to teleport. Bump the _v2 suffix if a field is ever added.
 *
 * @param costMode "durability", "xp" or "none"
 * @param cost units a teleport in the same dimension costs
 * @param crossExtra extra units when the destination is in another dimension
 * @param usesLeft durability points left (durability mode), else 0
 * @param cooldownSeconds the configured cooldown
 * @param cooldownLeft seconds still to wait right now
 */
public record OpenMirrorPayload(List<MirrorEntry> entries, String costMode, int cost, int crossExtra, int usesLeft,
                                int cooldownSeconds, int cooldownLeft) implements CustomPacketPayload {
    public static final Type<OpenMirrorPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmirror", "open_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMirrorPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                int n = Math.min(p.entries.size(), MirrorEntry.MAX_ENTRIES);
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) p.entries.get(i).write(buf);
                buf.writeUtf(p.costMode, 16);
                buf.writeVarInt(p.cost);
                buf.writeVarInt(p.crossExtra);
                buf.writeVarInt(p.usesLeft);
                buf.writeVarInt(p.cooldownSeconds);
                buf.writeVarInt(p.cooldownLeft);
            },
            buf -> {
                int n = buf.readVarInt();
                if (n < 0 || n > MirrorEntry.MAX_ENTRIES) throw new IllegalArgumentException("too many entries: " + n);
                List<MirrorEntry> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(MirrorEntry.read(buf));
                return new OpenMirrorPayload(List.copyOf(list), buf.readUtf(16), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readVarInt(), buf.readVarInt());
            });

    @Override
    public Type<OpenMirrorPayload> type() {
        return TYPE;
    }
}
