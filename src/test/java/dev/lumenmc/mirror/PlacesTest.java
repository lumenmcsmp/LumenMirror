package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlacesTest {
    @TempDir
    Path dir;

    @Test
    void parsesAnArrayAndSkipsBadEntries() {
        List<Place> l = LocalPlaces.parse("""
                [{"id":"base1","name":"Home","category":"BASE","dimension":"minecraft:overworld","x":1,"y":64,"z":2,"mirror":true},
                 {"id":"bad id!","name":"x","x":0,"y":0,"z":0,"mirror":true},
                 {"id":"nocoords","name":"x"},
                 {"id":"base1","name":"dup","x":0,"y":0,"z":0,"mirror":true},
                 {"id":"hidden","name":"Secret","category":"weird","x":0,"y":0,"z":0}]
                """);
        assertEquals(2, l.size());
        assertEquals("base", l.get(0).category());
        assertEquals("otro", l.get(1).category());
        assertFalse(l.get(1).mirror());
    }

    @Test
    void parsesObjectForm() {
        assertEquals(1, LocalPlaces.parse("{\"places\":[{\"id\":\"a\",\"x\":0,\"y\":0,\"z\":0,\"mirror\":true}]}").size());
        assertEquals(0, LocalPlaces.parse("{}").size());
    }

    @Test
    void localProviderReloadsWhenTheFileChanges() throws Exception {
        Path f = dir.resolve("p.json");
        LocalPlaces lp = new LocalPlaces(f);
        assertTrue(lp.list().isEmpty());
        Files.writeString(f, "[{\"id\":\"a\",\"x\":0,\"y\":0,\"z\":0,\"mirror\":true}]");
        Files.setLastModifiedTime(f, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assertEquals(1, lp.list().size());
        assertTrue(lp.get("a").isPresent());
        assertTrue(lp.get("zzz").isEmpty());
    }

    @Test
    void dimensionTooLongForThePacketIsRejected() {
        // writeUtf(dimension, 64) would throw while sending the list and kick whoever opens the mirror
        assertNull(new Place("a", "A", "base", "minecraft:" + "x".repeat(60), 0, 0, 0, true).sanitized());
        assertNotNull(new Place("a", "A", "base", "minecraft:overworld", 0, 0, 0, true).sanitized());
    }

    @Test
    void idValidation() {
        assertTrue(Place.validId("farm_1.north:x-2"));
        assertFalse(Place.validId(""));
        assertFalse(Place.validId(null));
        assertFalse(Place.validId("a b"));
        assertFalse(Place.validId("x".repeat(65)));
    }

    @Test
    void providersFilterHiddenAndSanitize() {
        Config.INSTANCE.panelConnection = true;
        PlaceProviders.clearExternal();
        PlaceProviders.register(new PlaceProvider() {
            public List<Place> list() {
                return List.of(new Place("a", " A ", "granja", "minecraft:overworld", 0, 0, 0, true),
                        new Place("b", "B", "base", "minecraft:overworld", 0, 0, 0, false),
                        new Place("c c", "bad", "base", "minecraft:overworld", 0, 0, 0, true));
            }

            public java.util.Optional<Place> get(String id) {
                return list().stream().filter(p -> p.id().equals(id)).findFirst();
            }
        });
        try {
            assertEquals(1, PlaceProviders.mirrorPlaces().size());
            assertEquals("A", PlaceProviders.mirrorPlaces().get(0).name());
            assertTrue(PlaceProviders.mirrorPlace("a").isPresent());
            assertTrue(PlaceProviders.mirrorPlace("b").isEmpty());
            assertTrue(PlaceProviders.mirrorPlace("nope").isEmpty());
            assertTrue(PlaceProviders.mirrorPlace("c c").isEmpty());
        } finally {
            PlaceProviders.clearExternal();
        }
    }
}
