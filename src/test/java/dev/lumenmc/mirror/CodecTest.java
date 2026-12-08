package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.mirror.net.MirrorEntry;
import dev.lumenmc.mirror.net.CanEditPayload;
import dev.lumenmc.mirror.net.OpenMarkerPayload;
import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.SavePlacePayload;
import dev.lumenmc.mirror.net.SavePlaceResultPayload;
import dev.lumenmc.mirror.net.TeleportRequestPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

class CodecTest {
    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        codec.encode(buf, value);
        T out = codec.decode(buf);
        assertEquals(0, buf.readableBytes());
        return out;
    }

    @Test
    void openPayloadRoundTrips() {
        OpenMirrorPayload p = new OpenMirrorPayload(List.of(
                new MirrorEntry("base1", "Casa ñandú", "base", "minecraft:overworld", true, ""),
                new MirrorEntry("f2", "Granja", "granja", "minecraft:the_nether", false, "Not enough")), "durability", 1, 2, 40, 30, 12);
        assertEquals(p, roundTrip(OpenMirrorPayload.CODEC, p));
    }

    @Test
    void requestAndResultRoundTrip() {
        TeleportRequestPayload q = new TeleportRequestPayload("base1", 9_000_000_000L);
        assertEquals(q, roundTrip(TeleportRequestPayload.CODEC, q));
        TeleportResultPayload r = new TeleportResultPayload(7, true, "ok", 30);
        assertEquals(r, roundTrip(TeleportResultPayload.CODEC, r));
    }

    @Test
    void channelIdsAreVersioned() {
        assertEquals("lumenmirror:open_v2", OpenMirrorPayload.TYPE.id().toString());
        assertEquals("lumenmirror:teleport_v2", TeleportRequestPayload.TYPE.id().toString());
        assertEquals("lumenmirror:result_v2", TeleportResultPayload.TYPE.id().toString());
    }

    @Test
    void oversizedListIsRejectedOnDecode() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeVarInt(100000);
        assertThrows(IllegalArgumentException.class, () -> OpenMirrorPayload.CODEC.decode(buf));
    }

    @Test
    void oversizedPlaceIdIsRejectedOnDecode() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUtf("x".repeat(500), 600);
        buf.writeLong(1);
        assertThrows(RuntimeException.class, () -> TeleportRequestPayload.CODEC.decode(buf));
    }

    @Test
    void entryListWriterCapsAtMax() {
        List<MirrorEntry> many = new ArrayList<>();
        for (int i = 0; i < MirrorEntry.MAX_ENTRIES + 10; i++) many.add(new MirrorEntry("p" + i, "n", "otro", "minecraft:overworld", true, ""));
        OpenMirrorPayload out = roundTrip(OpenMirrorPayload.CODEC, new OpenMirrorPayload(many, "none", 0, 0, 0, 0, 0));
        assertEquals(MirrorEntry.MAX_ENTRIES, out.entries().size());
    }

    @Test
    void savePayloadsRoundTrip() {
        SavePlacePayload q = new SavePlacePayload(SavePlacePayload.HERE, "Casa ñandú", "base", "cerca del río", 9_000_000_000L);
        assertEquals(q, roundTrip(SavePlacePayload.CODEC, q));
        SavePlaceResultPayload r = new SavePlaceResultPayload(5, false, "Ya existe");
        assertEquals(r, roundTrip(SavePlaceResultPayload.CODEC, r));
        assertEquals(new CanEditPayload(true), roundTrip(CanEditPayload.CODEC, new CanEditPayload(true)));
        assertEquals(new OpenMarkerPayload(77), roundTrip(OpenMarkerPayload.CODEC, new OpenMarkerPayload(77)));
    }

    @Test
    void newChannelsAreVersionedAndOpenListIsUnchanged() {
        assertEquals("lumenmirror:save_place_v1", SavePlacePayload.TYPE.id().toString());
        assertEquals("lumenmirror:save_result_v1", SavePlaceResultPayload.TYPE.id().toString());
        assertEquals("lumenmirror:can_edit_v1", CanEditPayload.TYPE.id().toString());
        assertEquals("lumenmirror:open_marker_v1", OpenMarkerPayload.TYPE.id().toString());
        // 0.1.0 clients keep the same list channel, so they still open the mirror
        assertEquals("lumenmirror:open_v2", OpenMirrorPayload.TYPE.id().toString());
    }

    @Test
    void oversizedSaveFieldsAreRejectedOnDecode() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUtf("here", 8);
        buf.writeUtf("x".repeat(1000), 2000);
        buf.writeUtf("base", 16);
        buf.writeUtf("", 1200);
        buf.writeLong(1);
        assertThrows(RuntimeException.class, () -> SavePlacePayload.CODEC.decode(buf));
    }
}
