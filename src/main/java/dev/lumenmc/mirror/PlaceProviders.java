package dev.lumenmc.mirror;

import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The registry of place providers. The first external one wins; the local file is the fallback. With {@code panelConnection} off the
 * mirror has no places at all: neither a provider nor the file is asked.
 */
public final class PlaceProviders {
    private static final List<PlaceProvider> EXTERNAL = new CopyOnWriteArrayList<>();
    private static PlaceProvider local = new LocalPlaces(java.nio.file.Path.of("config", "lumenmirror-places.json"));
    private static LocalPlaces localFile;

    private PlaceProviders() {}

    public static void register(PlaceProvider p) {
        EXTERNAL.add(p);
        LumenMirror.LOGGER.info("Place provider registered: {}", p.name());
    }

    public static void clearExternal() {
        EXTERNAL.clear();
    }

    /** Called at startup: sets up the local file and loads providers declared through the "lumenmirror-places" entrypoint. */
    static void init() {
        LocalPlaces lp = new LocalPlaces(FabricLoader.getInstance().getConfigDir().resolve("lumenmirror-places.json"));
        local = lp;
        localFile = lp;
        ensureLocalFile();
        for (PlaceProvider p : FabricLoader.getInstance().getEntrypoints("lumenmirror-places", PlaceProvider.class)) register(p);
    }

    /** Creates the empty local places file, only when the panel connection is on. */
    static void ensureLocalFile() {
        if (localFile != null && Config.INSTANCE.panelConnection) localFile.ensureFile();
    }

    public static void setLocal(PlaceProvider p) {
        local = p;
    }

    public static PlaceProvider active() {
        return EXTERNAL.isEmpty() ? local : EXTERNAL.get(0);
    }

    /** Places the mirror may use: the provider's, with mirror = true, sanitized. */
    public static List<Place> mirrorPlaces() {
        List<Place> out = new ArrayList<>();
        if (!Config.INSTANCE.panelConnection) return out;
        try {
            for (Place p : active().list()) {
                Place s = p == null || !p.mirror() ? null : p.sanitized();
                if (s != null) out.add(s);
            }
        } catch (RuntimeException e) {
            LumenMirror.LOGGER.error("Place provider {} failed", active().name(), e);
        }
        return out;
    }

    /** One place by id, only when it is a mirror place. A hidden or unknown id gives the same empty answer. */
    public static Optional<Place> mirrorPlace(String id) {
        if (!Config.INSTANCE.panelConnection || !Place.validId(id)) return Optional.empty();
        try {
            return active().get(id).filter(Place::mirror).map(Place::sanitized);
        } catch (RuntimeException e) {
            LumenMirror.LOGGER.error("Place provider {} failed", active().name(), e);
            return Optional.empty();
        }
    }
}
