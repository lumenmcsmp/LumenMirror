package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.server.api.LumenMCPlacesApi;
import dev.lumenmc.server.compat.LumenMirrorPlaces;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PanelConnectionTest {
    @TempDir
    Path dir;

    @AfterEach
    void restore() {
        Config.INSTANCE = new Config();
        PlaceProviders.clearExternal();
    }

    @Test
    void offByDefaultAlsoForOlderConfigs() throws Exception {
        assertFalse(new Config().panelConnection);
        Path f = dir.resolve("lumenmirror.json");
        Files.writeString(f, "{\"enabled\": true, \"cooldownSeconds\": 5}");
        assertTrue(Config.reload(f));
        assertFalse(Config.INSTANCE.panelConnection);
        assertEquals(5, Config.INSTANCE.cooldownSeconds);
        assertTrue(Files.readString(f).contains("\"panelConnection\": false"));
    }

    @Test
    void brokenConfigIsNeverOverwritten() throws Exception {
        Path f = dir.resolve("lumenmirror.json");
        Files.writeString(f, "{\"cooldownSeconds\": ");
        assertFalse(Config.reload(f));
        assertFalse(Config.setPanelConnection(f, true));
        assertFalse(Config.INSTANCE.panelConnection);
        assertEquals("{\"cooldownSeconds\": ", Files.readString(f));
    }

    /** The adapter shipped by the real LumenMC Server jar, over a made-up API: used only with the connection on. */
    @Test
    void theLumenMcAdapterIsOnlyUsedWithTheConnectionOn() {
        var info = new LumenMCPlacesApi.PlaceInfo(7, "Test base", "base", null, "base", true, true,
                Map.of("minecraft:overworld", new LumenMCPlacesApi.Point(1, 64, 2)));
        int[] asked = {0};
        LumenMCPlacesApi api = (LumenMCPlacesApi) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{LumenMCPlacesApi.class},
                (proxy, method, args) -> {
                    asked[0]++;
                    return switch (method.getName()) {
                        case "list" -> List.of(info);
                        case "onChange" -> (Runnable) () -> { };
                        default -> null;
                    };
                });
        PlaceProviders.register(new LumenMirrorPlaces(() -> Optional.of(api)));
        assertTrue(PlaceProviders.mirrorPlaces().isEmpty());
        assertTrue(PlaceProviders.mirrorPlace("place-7-ow").isEmpty());
        assertEquals(0, asked[0]);
        Config.INSTANCE.panelConnection = true;
        assertEquals(1, PlaceProviders.mirrorPlaces().size());
        assertTrue(PlaceProviders.mirrorPlace("place-7-ow").isPresent());
    }
}
