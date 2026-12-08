package dev.lumenmc.mirror.save;

import dev.lumenmc.mirror.LumenMirror;
import net.fabricmc.loader.api.FabricLoader;

/** Holds the active {@link SavePlaceBackend}. The SlayCraft adapter is installed only if that mod is loaded. */
public final class SaveBackends {
    private static volatile SavePlaceBackend backend;
    private static volatile boolean warned;

    private SaveBackends() {}

    public static void init() {
        if (!FabricLoader.getInstance().isModLoaded("slaycraft-server")) return;
        try {
            backend = new SlayCraftBackend();
            LumenMirror.LOGGER.info("SlayCraft places API found: saving places is available to operators");
        } catch (Throwable t) {
            LumenMirror.LOGGER.warn("SlayCraft is loaded but its places API could not be used: {}", t.toString());
        }
    }

    /** The backend, or null when none is installed. */
    public static SavePlaceBackend current() {
        return backend;
    }

    /** Test hook: use another backend (null removes it). */
    public static void use(SavePlaceBackend b) {
        backend = b;
    }

    public static boolean available() {
        SavePlaceBackend b = backend;
        if (b == null) return false;
        try {
            return b.available();
        } catch (LinkageError e) {
            // the other mod is loaded but its API is not the one we compiled against (an older version): act as if it was absent
            if (!warned) {
                warned = true;
                LumenMirror.LOGGER.warn("The SlayCraft places API is not usable ({}); saving places is off", e.toString());
            }
            return false;
        }
    }
}
