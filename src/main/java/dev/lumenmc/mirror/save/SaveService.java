package dev.lumenmc.mirror.save;

import dev.lumenmc.mirror.Config;
import dev.lumenmc.mirror.Lang;
import dev.lumenmc.mirror.LumenMirror;
import dev.lumenmc.mirror.MirrorService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.Commands;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

/**
 * "Save this place": the server side. The client sends only a name, a category and a note; who the player is, whether they may save,
 * where they stand and in which dimension are all decided here, every time.
 */
public final class SaveService {
    /** Is this player an operator (permission level 2)? Replaceable in tests. */
    public static Predicate<ServerPlayer> adminCheck = p -> Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack());

    /** Brings a backend answer back to the server thread. Replaceable in tests. */
    public static volatile java.util.function.Function<MinecraftServer, Executor> hop = server -> server::execute;

    private static final Set<UUID> IN_FLIGHT = new HashSet<>();

    private SaveService() {}

    public static boolean isAdmin(ServerPlayer p) {
        return adminCheck.test(p);
    }

    /** May this player save places and handle markers? Anyone, unless {@code savingOpsOnly}. */
    public static boolean maySave(ServerPlayer p) {
        return !Config.INSTANCE.savingOpsOnly || isAdmin(p);
    }

    /** Should this player see the "Save this place" button? */
    public static boolean canEdit(ServerPlayer p) {
        Config c = Config.INSTANCE;
        return c.enabled && c.panelConnection && c.saveButtonEnabled && SaveBackends.available() && maySave(p);
    }

    static String lang(ServerPlayer p) {
        return p.clientInformation().language();
    }

    /** Saves the place where the player stands, using the mirror they hold. Always answers (never throws). */
    public static CompletableFuture<Outcome> saveHere(ServerPlayer p, String name, String category, String note) {
        String lang = lang(p);
        Config cfg = Config.INSTANCE;
        if (!cfg.enabled || !cfg.saveButtonEnabled) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.save.off")));
        if (!cfg.panelConnection) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.save.panel_off")));
        if (MirrorService.heldMirror(p).isEmpty()) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.denied.no_item")));
        if (!p.isAlive() || p.isDeadOrDying() || p.isSpectator()) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.denied.dead")));
        // the position and the dimension are the player's own, never the client's
        BlockPos pos = p.blockPosition();
        String dim = p.level().dimension().identifier().toString();
        return submit(p, name, category, note, dim, pos, "game", null);
    }

    /** Shared by the "here" flow and the marker block flow: permission, backend, validation, call, translate. */
    static CompletableFuture<Outcome> submit(ServerPlayer p, String name, String category, String note, String dim, BlockPos pos,
                                             String source, String sourceRef) {
        String lang = lang(p);
        if (!maySave(p)) return done(Outcome.fail(Lang.tr(lang, SaveResult.NOT_ADMIN.langKey(), "")));
        SavePlaceBackend backend = SaveBackends.current();
        if (backend == null || !SaveBackends.available()) return done(Outcome.fail(Lang.tr(lang, SaveResult.UNAVAILABLE.langKey(), "")));
        SaveValidator.Checked c = SaveValidator.check(name, category, note);
        if (!c.ok()) return done(Outcome.fail(Lang.tr(lang, c.error())));
        if (!SaveValidator.dimensionAllowed(dim)) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.save.bad_dimension")));
        if (!SaveValidator.positionAllowed(pos.getX(), pos.getY(), pos.getZ())) {
            return done(Outcome.fail(Lang.tr(lang, SaveResult.INVALID.langKey(), "")));
        }
        UUID id = p.getUUID();
        synchronized (IN_FLIGHT) {
            if (!IN_FLIGHT.add(id)) return done(Outcome.fail(Lang.tr(lang, "lumenmirror.save.busy")));
        }
        SaveRequest req = new SaveRequest(id, p.getGameProfile().name(), c.name(), c.category(), c.note(), dim,
                pos.getX(), pos.getY(), pos.getZ(), source, sourceRef);
        boolean admin = isAdmin(p);
        Executor onServer = hop.apply(p.level().getServer());
        CompletableFuture<Outcome> out = new CompletableFuture<>();
        CompletableFuture<SaveResult> call;
        try {
            call = backend.create(req);
        } catch (RuntimeException | LinkageError e) {
            LumenMirror.LOGGER.warn("Saving a place threw: {}", e.toString());
            call = CompletableFuture.completedFuture(SaveResult.UNAVAILABLE);
        }
        if (call == null) call = CompletableFuture.completedFuture(SaveResult.UNAVAILABLE);
        call = guard(call, timeoutMillis);
        call.whenComplete((r, err) -> onServer.execute(() -> {
            synchronized (IN_FLIGHT) {
                IN_FLIGHT.remove(id);
            }
            SaveResult res = err != null || r == null ? SaveResult.UNAVAILABLE : r;
            if (err != null) LumenMirror.LOGGER.warn("Saving a place failed: {}", err.toString());
            // the panel only lets operators change an existing place: a repeated marker spot with other data comes back like this
            String text = res == SaveResult.ADMIN_REQUIRED && sourceRef != null && !admin
                    ? Lang.tr(lang, "lumenmirror.save.exists_admin_required") : message(lang, res, c.name());
            out.complete(new Outcome(res.success(), text, res));
        }));
        return out;
    }

    /** How long a backend may take before the save counts as failed (a future that never completes would lock the player as "busy"). */
    public static volatile long timeoutMillis = 30_000;

    /** The same future, but failing with a TimeoutException when it does not complete in time. */
    static <T> CompletableFuture<T> guard(CompletableFuture<T> f, long millis) {
        return f.orTimeout(millis, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** The translated message for a backend result. */
    public static String message(String lang, SaveResult r, String placeName) {
        return Lang.tr(lang, r.langKey(), placeName);
    }

    private static CompletableFuture<Outcome> done(Outcome o) {
        return CompletableFuture.completedFuture(o);
    }
}
