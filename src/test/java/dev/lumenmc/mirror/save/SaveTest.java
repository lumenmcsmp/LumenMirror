package dev.lumenmc.mirror.save;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.mirror.Lang;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.lumenmc.server.panel.Result;
import org.junit.jupiter.api.Test;

class SaveTest {
    @Test
    void validNameCategoryNote() {
        var c = SaveValidator.check("  Casa ñandú  ", "BASE", "  cerca del río ");
        assertTrue(c.ok());
        assertEquals("Casa ñandú", c.name());
        assertEquals("base", c.category());
        assertEquals("cerca del río", c.note());
        assertNull(SaveValidator.check("x", "otro", "   ").note());
        assertNull(SaveValidator.check("x", "otro", null).note());
    }

    @Test
    void nameBounds() {
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check("", "base", null).error());
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check("   ", "base", null).error());
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check(null, "base", null).error());
        assertTrue(SaveValidator.check("a".repeat(60), "base", null).ok());
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check("a".repeat(61), "base", null).error());
        // the panel counts Java chars: 31 emojis are 62
        assertTrue(SaveValidator.check("\uD83C\uDFE0".repeat(30), "base", null).ok());
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check("\uD83C\uDFE0".repeat(31), "base", null).error());
        assertEquals("lumenmirror.save.bad_name", SaveValidator.check("a\u0000b", "base", null).error());
    }

    @Test
    void noteBounds() {
        assertTrue(SaveValidator.check("n", "base", "a".repeat(300)).ok());
        assertEquals("lumenmirror.save.bad_note", SaveValidator.check("n", "base", "a".repeat(301)).error());
        assertEquals("lumenmirror.save.bad_note", SaveValidator.check("n", "base", "a\u0007b").error());
        assertTrue(SaveValidator.check("n", "base", "line1\nline2").ok());
    }

    @Test
    void onlyBaseAndOtroCategories() {
        assertTrue(SaveValidator.check("n", "otro", null).ok());
        for (String bad : new String[]{"granja", "proyecto", "", null, "../x"}) {
            assertEquals("lumenmirror.save.bad_category", SaveValidator.check("n", bad, null).error(), String.valueOf(bad));
        }
    }

    @Test
    void dimensionsAndPositions() {
        assertTrue(SaveValidator.dimensionAllowed("minecraft:overworld"));
        assertTrue(SaveValidator.dimensionAllowed("minecraft:the_nether"));
        assertFalse(SaveValidator.dimensionAllowed("minecraft:the_end"));
        assertFalse(SaveValidator.dimensionAllowed(null));
        assertTrue(SaveValidator.positionAllowed(0, -64, 0));
        assertTrue(SaveValidator.positionAllowed(-30_000_000, 320, 30_000_000));
        assertFalse(SaveValidator.positionAllowed(0, 321, 0));
        assertFalse(SaveValidator.positionAllowed(0, -65, 0));
        assertFalse(SaveValidator.positionAllowed(30_000_001, 0, 0));
    }

    @Test
    void markerRefIsStableAndShort() {
        assertEquals("minecraft:overworld:10,64,-20", SaveValidator.markerRef("minecraft:overworld", 10, 64, -20));
        assertTrue(SaveValidator.markerRef("minecraft:the_nether", -30_000_000, 320, -30_000_000).length() <= 120);
    }

    @Test
    void everyResultHasAMessageInBothLanguages() {
        for (SaveResult r : SaveResult.values()) {
            for (String lang : new String[]{"en_us", "es_ar"}) {
                String msg = Lang.tr(lang, r.langKey(), "Casa");
                assertNotEquals(r.langKey(), msg, r + " " + lang);
            }
        }
        assertEquals("Place \"Casa\" saved", Lang.tr("en_us", SaveResult.CREATED.langKey(), "Casa"));
        assertEquals("Lugar \"Casa\" guardado", Lang.tr("es_ar", SaveResult.CREATED.langKey(), "Casa"));
        assertEquals("Ya existe un lugar llamado \"Casa\"", Lang.tr("es_AR", SaveResult.NAME_TAKEN.langKey(), "Casa"));
    }

    @Test
    void successOnlyForOkAndCreated() {
        for (SaveResult r : SaveResult.values()) assertEquals(r == SaveResult.OK || r == SaveResult.CREATED, r.success(), r.name());
    }

    @Test
    void everyPanelResultMapsToTheSameNamedResult() {
        for (Result r : Result.values()) assertEquals(r.name(), LumenMcBackend.map(r).name());
        assertEquals(SaveResult.UNAVAILABLE, LumenMcBackend.map(null));
        assertEquals(Result.values().length, SaveResult.values().length, "a result was added on one side only");
    }

    @Test
    void everyOtherLangKeyUsedByTheSaveFlowExists() {
        for (String k : new String[]{"lumenmirror.save.off", "lumenmirror.save.busy", "lumenmirror.save.bad_name", "lumenmirror.save.bad_note",
                "lumenmirror.save.bad_category", "lumenmirror.save.bad_dimension", "lumenmirror.marker.off", "lumenmirror.marker.not_admin",
                "lumenmirror.marker.blocked", "lumenmirror.marker.expired", "lumenmirror.marker.need_item", "lumenmirror.marker.placed",
                "lumenmirror.marker.protected", "lumenmirror.marker.removed", "item.lumenmirror.place_marker", "lumenmirror.tooltip.marker",
                "lumenmirror.screen.save", "lumenmirror.dialog.name", "lumenmirror.dialog.note", "lumenmirror.dialog.category"}) {
            assertNotEquals(k, Lang.tr("en_us", k, "x"), k);
            assertNotEquals(k, Lang.tr("es_ar", k, "x"), k);
        }
    }

    @Test
    void markerStorePersistsAndForgets() throws Exception {
        Path f = Files.createTempDirectory("lumenmirror-markers").resolve("w").resolve("markers.json");
        MarkerStore s = new MarkerStore(f);
        var m = new MarkerStore.Marker("minecraft:overworld", 1, 64, -3, "Casa", "base", "u", "Lei");
        s.put(m);
        s.put(new MarkerStore.Marker("minecraft:the_nether", 1, 64, -3, "Portal", "otro", "u", "Lei"));
        assertEquals(2, s.size());
        MarkerStore again = new MarkerStore(f);
        assertEquals(m, again.get("minecraft:overworld", 1, 64, -3));
        assertNull(again.get("minecraft:overworld", 1, 65, -3));
        assertEquals(m, again.remove("minecraft:overworld", 1, 64, -3));
        assertNull(again.remove("minecraft:overworld", 1, 64, -3));
        assertEquals(1, new MarkerStore(f).size());
        assertEquals("minecraft:overworld:1,64,-3", m.placeRef());
    }

    @Test
    void corruptMarkerFileIsIgnored() throws Exception {
        Path f = Files.createTempFile("markers", ".json");
        Files.writeString(f, "{not json");
        assertEquals(0, new MarkerStore(f).size());
    }

    @Test
    void unreadableMarkersFileIsKeptAside(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path f = dir.resolve("markers.json");
        Files.writeString(f, "[{\"x\": \"not a number\"}");
        MarkerStore s = new MarkerStore(f);
        assertEquals(0, s.size());
        s.put(new MarkerStore.Marker("minecraft:overworld", 1, 2, 3, "A", "base", "u", "Lei"));
        try (var l = Files.list(dir)) {
            assertEquals(1, l.filter(p -> p.getFileName().toString().startsWith("markers.json.corrupt-")).count());
        }
    }

    @Test
    void aBackendThatNeverAnswersTimesOut() throws Exception {
        var never = new java.util.concurrent.CompletableFuture<SaveResult>();
        var guarded = SaveService.guard(never, 50);
        var ex = assertThrows(java.util.concurrent.ExecutionException.class, () -> guarded.get(5, java.util.concurrent.TimeUnit.SECONDS));
        assertInstanceOf(java.util.concurrent.TimeoutException.class, ex.getCause());
    }

    @Test
    void aLinkageErrorFromTheOtherModMeansUnavailable() {
        SavePlaceBackend old = SaveBackends.current();
        SaveBackends.use(new SavePlaceBackend() {
            public boolean available() {
                throw new NoClassDefFoundError("dev/lumenmc/server/api/LumenMCPlacesApi");
            }

            public java.util.concurrent.CompletableFuture<SaveResult> create(SaveRequest r) {
                throw new NoSuchMethodError("createPlace");
            }
        });
        try {
            assertFalse(SaveBackends.available());
        } finally {
            SaveBackends.use(old);
        }
    }
}
