package dev.lumenmc.mirror.save;

import dev.lumenmc.mirror.Config;
import dev.lumenmc.mirror.Lang;
import dev.lumenmc.mirror.LumenMirror;
import dev.lumenmc.mirror.MirrorItems;
import dev.lumenmc.mirror.net.OpenMarkerPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Place markers: a vanilla lodestone that the world's {@link MarkerStore} knows is a marker. No custom block is registered, so the block
 * looks and loads like any lodestone on every client. Placing it (operators only) saves a place in the panel with source "block"; the
 * place reference is the block position, so placing again at the same spot updates the same place. Breaking it removes only the local
 * marker: the game has no way to delete a place, the panel keeps it.
 */
public final class MarkerService {
    /** The block that stands for a marker. */
    public static final net.minecraft.world.level.block.Block BLOCK = Blocks.LODESTONE;
    static final long PENDING_TICKS = 20 * 120;

    private record Pending(String dimension, BlockPos pos, long nonce, int tick) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static MarkerStore store;
    private static final java.util.Random RANDOM = new java.util.Random();

    private MarkerService() {}

    public static void start(MinecraftServer server) {
        store = new MarkerStore(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("lumenmirror").resolve("markers.json"));
        PENDING.clear();
    }

    public static MarkerStore store() {
        return store;
    }

    /** Test hook. */
    public static void useStore(MarkerStore s) {
        store = s;
    }

    public static void forget(UUID id) {
        PENDING.remove(id);
    }

    private static String lang(ServerPlayer p) {
        return p.clientInformation().language();
    }

    private static void tell(ServerPlayer p, String text) {
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(text), true);
    }

    static boolean placeable(ServerLevel level, BlockPos pos) {
        if (!level.isInsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        BlockState s = level.getBlockState(pos);
        return s.canBeReplaced() && s.getFluidState().isEmpty()
                && level.isUnobstructed(BLOCK.defaultBlockState(), pos, CollisionContext.empty());
    }

    /** Right click with the marker item on a block. Returns the pending nonce, or an error text (nonce is -1). */
    public record Begin(long nonce, String error) {
        public boolean ok() {
            return error == null;
        }
    }

    /** Starts a placement: checks the player and the spot and, if fine, asks the client for the name. */
    public static Begin begin(ServerPlayer p, BlockPos clicked, Direction face, boolean sendDialog) {
        String lang = lang(p);
        Config cfg = Config.INSTANCE;
        if (!cfg.enabled || !cfg.placeMarkerEnabled) return new Begin(-1, Lang.tr(lang, "lumenmirror.marker.off"));
        if (!cfg.panelConnection) return new Begin(-1, Lang.tr(lang, "lumenmirror.marker.panel_off"));
        if (!SaveService.isAdmin(p)) return new Begin(-1, Lang.tr(lang, "lumenmirror.marker.not_admin"));
        if (!SaveBackends.available()) return new Begin(-1, Lang.tr(lang, SaveResult.UNAVAILABLE.langKey(), ""));
        ServerLevel level = (ServerLevel) p.level();
        String dim = level.dimension().identifier().toString();
        if (!SaveValidator.dimensionAllowed(dim)) return new Begin(-1, Lang.tr(lang, "lumenmirror.save.bad_dimension"));
        BlockPos target = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(face);
        if (!placeable(level, target)) return new Begin(-1, Lang.tr(lang, "lumenmirror.marker.blocked"));
        if (sendDialog && !ServerPlayNetworking.canSend(p, OpenMarkerPayload.TYPE)) {
            return new Begin(-1, Lang.tr(lang, "lumenmirror.no_client"));
        }
        long nonce = RANDOM.nextLong() & Long.MAX_VALUE;
        PENDING.put(p.getUUID(), new Pending(dim, target.immutable(), nonce, p.tickCount));
        if (sendDialog) ServerPlayNetworking.send(p, new OpenMarkerPayload(nonce));
        return new Begin(nonce, null);
    }

    private static InteractionHand handWithMarker(ServerPlayer p) {
        if (MirrorItems.isMarker(p.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (MirrorItems.isMarker(p.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    /**
     * The answer of the dialog: re-checks everything, places the lodestone, remembers it, asks the backend to save the place, and undoes
     * the block (giving the item back) if the backend refuses.
     */
    public static CompletableFuture<Outcome> confirm(ServerPlayer p, String name, String category, String note, long nonce) {
        String lang = lang(p);
        Pending pend = PENDING.remove(p.getUUID());
        if (pend == null || pend.nonce != nonce || p.tickCount - pend.tick > PENDING_TICKS) {
            return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.expired")));
        }
        ServerLevel level = (ServerLevel) p.level();
        if (!level.dimension().identifier().toString().equals(pend.dimension)) {
            return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.expired")));
        }
        if (!p.isAlive() || p.isSpectator()) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.denied.dead")));
        InteractionHand hand = handWithMarker(p);
        if (hand == null) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.need_item")));
        Config cfg = Config.INSTANCE;
        if (!cfg.enabled || !cfg.placeMarkerEnabled) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.off")));
        if (!cfg.panelConnection) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.panel_off")));
        if (!SaveService.isAdmin(p)) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.not_admin")));
        SaveValidator.Checked c = SaveValidator.check(name, category, note);
        if (!c.ok()) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, c.error())));
        if (!SaveBackends.available()) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, SaveResult.UNAVAILABLE.langKey(), "")));
        BlockPos pos = pend.pos;
        if (!placeable(level, pos)) return CompletableFuture.completedFuture(Outcome.fail(Lang.tr(lang, "lumenmirror.marker.blocked")));

        level.setBlock(pos, BLOCK.defaultBlockState(), 3);
        MarkerStore.Marker m = new MarkerStore.Marker(pend.dimension, pos.getX(), pos.getY(), pos.getZ(), c.name(), c.category(),
                p.getUUID().toString(), p.getGameProfile().name());
        store.put(m);
        boolean consumed = !p.isCreative();
        if (consumed) p.getItemInHand(hand).shrink(1);

        // the place is saved standing on top of the marker
        CompletableFuture<Outcome> saved = SaveService.submit(p, c.name(), c.category(), c.note(), pend.dimension, pos.above(), "block", m.placeRef());
        return saved.thenApply(o -> {
            if (o.ok()) return new Outcome(true, Lang.tr(lang, "lumenmirror.marker.placed", c.name()), o.result());
            undo(level, pos, m);
            if (consumed) giveBack(p);
            return o;
        });
    }

    private static void undo(ServerLevel level, BlockPos pos, MarkerStore.Marker m) {
        store.remove(m.dimension(), m.x(), m.y(), m.z());
        if (level.getBlockState(pos).is(BLOCK)) level.removeBlock(pos, false);
    }

    private static void giveBack(ServerPlayer p) {
        ItemStack stack = MirrorItems.createMarker(1);
        p.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
    }

    /**
     * An operator (or anyone) breaks a lodestone. If it is a marker the vanilla break is cancelled: non-operators are refused; for an
     * operator the block and the local marker are removed here, with no drop, and the item is given back. Returns false to cancel.
     */
    public static boolean onBreak(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        if (store == null || !state.is(BLOCK)) return true;
        String dim = level.dimension().identifier().toString();
        MarkerStore.Marker m = store.get(dim, pos.getX(), pos.getY(), pos.getZ());
        if (m == null) return true;
        String lang = lang(p);
        if (!SaveService.isAdmin(p)) {
            tell(p, Lang.tr(lang, "lumenmirror.marker.protected"));
            return false;
        }
        store.remove(dim, pos.getX(), pos.getY(), pos.getZ());
        level.removeBlock(pos, false);
        if (!p.isCreative()) giveBack(p);
        tell(p, Lang.tr(lang, "lumenmirror.marker.removed", m.name()));
        LumenMirror.LOGGER.info("{} removed the place marker '{}' at {} {}; the place stays in the panel", p.getGameProfile().name(), m.name(), dim, pos.toShortString());
        return false;
    }

    /** Drops the markers whose block is gone (an explosion, a piston, another mod). Only looks at loaded chunks. */
    public static void cleanup(MinecraftServer server) {
        if (store == null) return;
        for (MarkerStore.Marker m : store.all()) {
            // a hand-edited markers.json can hold an invalid dimension id: skip it, never throw inside the server tick
            Identifier dim = Identifier.tryParse(m.dimension());
            if (dim == null) continue;
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
            if (level == null) continue;
            BlockPos pos = new BlockPos(m.x(), m.y(), m.z());
            if (level.hasChunkAt(pos) && !level.getBlockState(pos).is(BLOCK)) {
                store.remove(m.dimension(), m.x(), m.y(), m.z());
                LumenMirror.LOGGER.info("Place marker '{}' at {} {} lost its block; marker forgotten, the place stays in the panel", m.name(), m.dimension(), pos.toShortString());
            }
        }
    }

    public static List<MarkerStore.Marker> markers() {
        return store == null ? List.of() : store.all();
    }
}
