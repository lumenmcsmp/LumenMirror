package dev.lumenmc.mirror;

import dev.lumenmc.mirror.net.MirrorEntry;
import dev.lumenmc.mirror.net.OpenMirrorPayload;
import dev.lumenmc.mirror.net.TeleportResultPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The server side of the mirror. Nothing the client sends is trusted but the place id: coordinates, dimension and cost all come from
 * the provider and the config, and every rule is checked again at the moment of the teleport.
 */
public final class MirrorService {
    private static Cooldowns cooldowns;
    private static final RateLimiter LIMITER = new RateLimiter(5, 100);
    private static final Map<UUID, Long> LAST_NONCE = new HashMap<>();

    /** Does the actual move. A test replaces it to simulate a teleport that fails. */
    public interface Teleporter {
        boolean teleport(ServerPlayer player, ServerLevel level, double x, double y, double z);
    }

    public static Teleporter teleporter = (p, lvl, x, y, z) ->
            p.teleportTo(lvl, x, y, z, Set.of(), p.getYRot(), p.getXRot(), true);

    /** Particles and sound at one end of a trip. A test replaces it to count them. */
    public static BiConsumer<ServerLevel, Vec3> effects = (level, at) -> {
        level.sendParticles(ParticleTypes.PORTAL, at.x, at.y + 1, at.z, 48, 0.3, 0.7, 0.3, 0.3);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
    };

    private MirrorService() {}

    /**
     * Shows what is left of the cooldown as the item cooldown bar (like the ender pearl) on the player's mirrors. Vanilla does not keep it
     * across a relog or a respawn, so it is applied again then.
     */
    public static void showCooldown(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) MirrorItems.addCooldownGroup(player.getInventory().getItem(i));
        if (cooldowns == null) return;
        int left = Gate.secondsLeft(Config.INSTANCE, now(player.level().getServer()), cooldowns.last(player.getUUID()));
        if (left > 0) player.getCooldowns().addCooldown(MirrorItems.COOLDOWN_GROUP, left * 20);
    }

    static void start(MinecraftServer server) {
        cooldowns = new Cooldowns(server.getWorldPath(LevelResource.ROOT).resolve("lumenmirror").resolve("cooldowns.json"));
    }

    public static void forget(UUID id) {
        LIMITER.forget(id);
        synchronized (LAST_NONCE) {
            LAST_NONCE.remove(id);
        }
    }

    /** Test hook: use another cooldown store. */
    public static void useCooldowns(Cooldowns c) {
        cooldowns = c;
    }

    public static Cooldowns cooldowns() {
        return cooldowns;
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static String lang(ServerPlayer p) {
        return p.clientInformation().language();
    }

    /** The mirror in the player's main hand, else the offhand, else empty. */
    public static ItemStack heldMirror(ServerPlayer p) {
        if (MirrorItems.isMirror(p.getMainHandItem())) return p.getMainHandItem();
        if (MirrorItems.isMirror(p.getOffhandItem())) return p.getOffhandItem();
        return ItemStack.EMPTY;
    }

    private static boolean usable(ServerPlayer p) {
        return p.isAlive() && !p.isDeadOrDying() && !p.isSpectator() && !p.hasDisconnected();
    }

    private static ServerLevel levelOf(MinecraftServer server, String dimension) {
        Identifier id = Identifier.tryParse(dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    private static int usesLeft(ItemStack stack) {
        return stack.isEmpty() ? 0 : Cost.usesLeft(stack.getDamageValue(), stack.getMaxDamage());
    }

    private static long ticksSinceCombat(ServerPlayer p) {
        long best = Long.MAX_VALUE;
        int a = p.getLastHurtByMobTimestamp();
        int b = p.getLastHurtMobTimestamp();
        if (a > 0) best = Math.min(best, p.tickCount - a);
        if (b > 0) best = Math.min(best, p.tickCount - b);
        return best;
    }

    private static String costText(String lang, Config cfg, int amount) {
        return switch (cfg.mode()) {
            case DURABILITY -> Lang.tr(lang, "lumenmirror.cost.durability", amount);
            case XP -> Lang.tr(lang, "lumenmirror.cost.xp", amount);
            case NONE -> Lang.tr(lang, "lumenmirror.cost.none");
        };
    }

    // ---- opening ---------------------------------------------------------------------------------------------

    /** Right click with the mirror: sends the list to the client, or says why not. */
    public static void open(ServerPlayer player) {
        Config cfg = Config.INSTANCE;
        String lang = lang(player);
        if (!cfg.enabled) {
            tell(player, Lang.tr(lang, Gate.Result.DISABLED.langKey()));
            return;
        }
        if (!cfg.panelConnection) {
            showCooldown(player);
            useHome(player);
            return;
        }
        ItemStack mirror = heldMirror(player);
        showCooldown(player);
        if (cfg.mode() == Config.CostMode.DURABILITY && usesLeft(mirror) == 0) {
            tell(player, Lang.tr(lang, Gate.Result.BROKEN.langKey()));
            return;
        }
        if (!ServerPlayNetworking.canSend(player, OpenMirrorPayload.TYPE)) {
            // no mod on this client: a clickable list in chat instead of the screen
            for (Component line : chatList(player)) player.sendSystemMessage(line);
            return;
        }
        if (ServerPlayNetworking.canSend(player, dev.lumenmc.mirror.net.CanEditPayload.TYPE)) {
            ServerPlayNetworking.send(player, new dev.lumenmc.mirror.net.CanEditPayload(dev.lumenmc.mirror.save.SaveService.canEdit(player)));
        }
        ServerPlayNetworking.send(player, buildOpen(player));
    }

    /** The payload for the screen. Public so the test can check the list without a client. */
    public static OpenMirrorPayload buildOpen(ServerPlayer player) {
        Config cfg = Config.INSTANCE;
        String lang = lang(player);
        ItemStack mirror = heldMirror(player);
        int uses = usesLeft(mirror);
        String here = player.level().dimension().identifier().toString();
        List<MirrorEntry> entries = new ArrayList<>();
        for (Place p : PlaceProviders.mirrorPlaces()) {
            boolean cross = !p.dimension().equals(here);
            String reason = "";
            if (levelOf(player.level().getServer(), p.dimension()) == null) reason = Lang.tr(lang, "lumenmirror.reason.no_dimension");
            else if (cross && !cfg.allowCrossDimension) reason = Lang.tr(lang, Gate.Result.DIMENSION.langKey());
            else if (!Cost.canPay(cfg, cross, uses, player.experienceLevel)) {
                reason = Lang.tr(lang, Gate.Result.NO_COST.langKey(), costText(lang, cfg, Cost.amount(cfg, cross)));
            }
            entries.add(new MirrorEntry(p.id(), p.name(), p.category(), p.dimension(), reason.isEmpty(), reason));
            if (entries.size() >= MirrorEntry.MAX_ENTRIES) break;
        }
        entries.sort(Comparator.comparing(e -> e.name().toLowerCase(java.util.Locale.ROOT)));
        long nowTick = now(player.level().getServer());
        int left = Gate.secondsLeft(cfg, nowTick, cooldowns == null ? -1 : cooldowns.last(player.getUUID()));
        return new OpenMirrorPayload(entries, cfg.mode().name().toLowerCase(java.util.Locale.ROOT), Cost.amount(cfg, false),
                cfg.mode() == Config.CostMode.NONE ? 0 : Cost.amount(cfg, true) - Cost.amount(cfg, false), uses,
                cfg.cooldownSeconds, left);
    }

    // ---- panel connection off: straight to the respawn point ---------------------------------------------------

    /** What happened on a direct trip: the result and the message the player gets. {@code fallback}: it ended at the world spawn. */
    public record HomeTrip(Gate.Result result, boolean fallback, String message) {}

    /** Using the mirror with the panel connection off: trip to the respawn point and tell the player how it went. */
    public static HomeTrip useHome(ServerPlayer player) {
        HomeTrip trip;
        if (!LIMITER.allow(player.getUUID(), now(player.level().getServer()))) {
            trip = new HomeTrip(Gate.Result.RATE_LIMIT, false, Lang.tr(lang(player), Gate.Result.RATE_LIMIT.langKey()));
        } else {
            trip = teleportHome(player);
        }
        // the world spawn warning goes to the chat so it is not missed; the rest to the action bar
        player.sendSystemMessage(Component.literal(trip.message()), !trip.fallback());
        return trip;
    }

    /**
     * Same rules, cost, rollback and cooldown as a trip to a place. The destination is what vanilla would use to respawn the player (bed or
     * respawn anchor in its dimension, else the world spawn), without using an anchor charge and without touching the saved respawn point.
     */
    public static HomeTrip teleportHome(ServerPlayer player) {
        Config cfg = Config.INSTANCE;
        MinecraftServer server = player.level().getServer();
        long tick = now(server);
        ItemStack mirror = heldMirror(player);
        int uses = usesLeft(mirror);
        boolean durability = cfg.mode() == Config.CostMode.DURABILITY;
        boolean broken = durability && uses == 0;
        boolean passenger = player.isPassenger() || player.isVehicle();
        // first without a destination: looking for the respawn point loads chunks, so refuse before when we can
        Gate.Result r = Gate.check(cfg, new Gate.Input(!mirror.isEmpty(), broken, true, false, usable(player), passenger,
                ticksSinceCombat(player), tick, cooldowns.last(player.getUUID()), true));
        if (r != Gate.Result.OK) return refused(player, r, false);

        // false: never use up a respawn anchor charge
        TeleportTransition to = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
        ServerPlayer.RespawnConfig own = player.getRespawnConfig();
        boolean fallback = own == null || to.missingRespawnBlock() || server.getLevel(own.respawnData().dimension()) == null;
        ServerLevel dest = to.newLevel();
        boolean cross = dest != player.level();
        r = Gate.check(cfg, new Gate.Input(true, broken, true, cross, true, passenger, ticksSinceCombat(player), tick,
                cooldowns.last(player.getUUID()), Cost.canPay(cfg, cross, uses, player.experienceLevel)));
        if (r == Gate.Result.OK) {
            r = chargeAndMove(player, mirror, dest, to.position().x, to.position().y, to.position().z, cross, tick);
        }
        if (r != Gate.Result.OK) return refused(player, r, cross);
        String key = !fallback ? "lumenmirror.home.ok" : own == null ? "lumenmirror.home.no_respawn" : "lumenmirror.home.missing";
        return new HomeTrip(r, fallback, Lang.tr(lang(player), key));
    }

    private static HomeTrip refused(ServerPlayer player, Gate.Result r, boolean cross) {
        Config cfg = Config.INSTANCE;
        String lang = lang(player);
        String msg = r == Gate.Result.NO_COST ? Lang.tr(lang, r.langKey(), costText(lang, cfg, Cost.amount(cfg, cross))) : denial(player, r, "");
        return new HomeTrip(r, false, msg);
    }

    // ---- teleporting -----------------------------------------------------------------------------------------

    /** Entry point for the network receiver: rate limit, replay check, teleport, answer. */
    public static void handleRequest(ServerPlayer player, String placeId, long nonce) {
        long tick = now(player.level().getServer());
        if (!LIMITER.allow(player.getUUID(), tick)) return;
        synchronized (LAST_NONCE) {
            Long prev = LAST_NONCE.get(player.getUUID());
            if (prev != null && nonce <= prev) return;
            LAST_NONCE.put(player.getUUID(), nonce);
        }
        Gate.Result r = teleport(player, placeId);
        String lang = lang(player);
        Config cfg = Config.INSTANCE;
        int left = Gate.secondsLeft(cfg, tick, cooldowns.last(player.getUUID()));
        String msg = r == Gate.Result.OK ? Lang.tr(lang, "lumenmirror.ok", placeName(placeId)) : denial(player, r, placeId);
        if (ServerPlayNetworking.canSend(player, TeleportResultPayload.TYPE)) {
            ServerPlayNetworking.send(player, new TeleportResultPayload(nonce, r == Gate.Result.OK, msg, left));
        }
    }


    // ---- chat fallback (clients without the mod) -------------------------------------------------------------

    /** Most places printed in chat for a client without the mod. */
    public static final int CHAT_MAX = 40;

    /**
     * The mirror list as chat lines: one numbered, clickable line per reachable place (it runs {@code /lumen mirror go <id>}), grey
     * lines with the reason for the others. Same data as the screen ({@link #buildOpen}); the server re-checks everything on click.
     */
    public static List<Component> chatList(ServerPlayer player) {
        String lang = lang(player);
        OpenMirrorPayload open = buildOpen(player);
        List<Component> out = new ArrayList<>();
        out.add(Component.literal(Lang.tr(lang, "lumenmirror.chat.header")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (open.entries().isEmpty()) out.add(Component.literal(Lang.tr(lang, "lumenmirror.screen.no_places")).withStyle(ChatFormatting.GRAY));
        int n = 0;
        for (MirrorEntry e : open.entries()) {
            if (++n > CHAT_MAX) {
                out.add(Component.literal(Lang.tr(lang, "lumenmirror.chat.more", open.entries().size() - CHAT_MAX)).withStyle(ChatFormatting.GRAY));
                break;
            }
            String cat = Lang.tr(lang, "lumenmirror.category." + e.category());
            MutableComponent line = Component.literal(n + ". ").withStyle(ChatFormatting.GRAY);
            if (e.reachable()) {
                Component hover = Component.literal(Lang.tr(lang, "lumenmirror.chat.click"));
                line.append(Component.literal(e.name()).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                        .withClickEvent(new ClickEvent.RunCommand("/lumen mirror go " + e.placeId()))
                        .withHoverEvent(new HoverEvent.ShowText(hover))));
                line.append(Component.literal(" (" + cat + ")").withStyle(ChatFormatting.DARK_GRAY));
            } else {
                line.append(Component.literal(e.name() + " (" + cat + "): " + e.reason()).withStyle(ChatFormatting.DARK_GRAY));
            }
            out.add(line);
        }
        StringBuilder info = new StringBuilder(Lang.tr(lang, "lumenmirror.screen.cost", costText(lang, Config.INSTANCE, open.cost())));
        if (open.crossExtra() > 0) info.append(" (").append(Lang.tr(lang, "lumenmirror.screen.cost_cross", costText(lang, Config.INSTANCE, open.crossExtra()))).append(")");
        if (open.cooldownLeft() > 0) info.append(" - ").append(Lang.tr(lang, "lumenmirror.screen.cooldown_left", open.cooldownLeft()));
        out.add(Component.literal(info.toString()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    /** {@code /lumen mirror go <id>}: same path as the packet (rate limit, every rule, cost), the answer goes to chat. */
    public static Gate.Result handleCommand(ServerPlayer player, String placeId) {
        long tick = now(player.level().getServer());
        if (!LIMITER.allow(player.getUUID(), tick)) {
            player.sendSystemMessage(Component.literal(Lang.tr(lang(player), "lumenmirror.denied.rate_limit")).withStyle(ChatFormatting.RED));
            return Gate.Result.RATE_LIMIT;
        }
        Gate.Result r = teleport(player, placeId);
        String lang = lang(player);
        if (r == Gate.Result.OK) {
            player.sendSystemMessage(Component.literal(Lang.tr(lang, "lumenmirror.ok", placeName(placeId))).withStyle(ChatFormatting.GREEN));
        } else {
            player.sendSystemMessage(Component.literal(denial(player, r, placeId)).withStyle(ChatFormatting.RED));
        }
        return r;
    }

    private static String placeName(String id) {
        return PlaceProviders.mirrorPlace(id).map(Place::name).orElse(id);
    }

    /** The translated reason a teleport was refused. */
    public static String denial(ServerPlayer player, Gate.Result r, String placeId) {
        Config cfg = Config.INSTANCE;
        String lang = lang(player);
        if (r == Gate.Result.COOLDOWN) {
            return Lang.tr(lang, r.langKey(), Gate.secondsLeft(cfg, now(player.level().getServer()), cooldowns.last(player.getUUID())));
        }
        if (r == Gate.Result.NO_COST) {
            Optional<Place> p = PlaceProviders.mirrorPlace(placeId);
            boolean cross = p.isPresent() && !p.get().dimension().equals(player.level().dimension().identifier().toString());
            return Lang.tr(lang, r.langKey(), costText(lang, cfg, Cost.amount(cfg, cross)));
        }
        if (r == Gate.Result.NO_PLACE && !cfg.panelConnection) return Lang.tr(lang, "lumenmirror.panel_off");
        return Lang.tr(lang, r.langKey());
    }

    /**
     * Checks every rule and, if all pass, finds a safe landing, charges the cost, moves the player and starts the cooldown. If the
     * move fails the charge is given back and the cooldown is not started.
     */
    public static Gate.Result teleport(ServerPlayer player, String placeId) {
        Config cfg = Config.INSTANCE;
        MinecraftServer server = player.level().getServer();
        long tick = now(server);
        ItemStack mirror = heldMirror(player);
        Optional<Place> place = PlaceProviders.mirrorPlace(placeId);
        ServerLevel dest = place.map(p -> levelOf(server, p.dimension())).orElse(null);
        boolean cross = dest != null && dest != player.level();
        int uses = usesLeft(mirror);
        boolean durability = cfg.mode() == Config.CostMode.DURABILITY;
        Gate.Input in = new Gate.Input(!mirror.isEmpty(), durability && uses == 0, place.isPresent() && dest != null, cross, usable(player),
                player.isPassenger() || player.isVehicle(), ticksSinceCombat(player), tick, cooldowns.last(player.getUUID()),
                Cost.canPay(cfg, cross, uses, player.experienceLevel));
        Gate.Result r = Gate.check(cfg, in);
        if (r != Gate.Result.OK) return r;

        Place pl = place.get();
        Optional<SafeSpot.Pos> spot = findSpot(dest, pl, cfg.safeSearchRadius);
        if (spot.isEmpty()) return Gate.Result.NO_SPOT;

        return chargeAndMove(player, mirror, dest, spot.get().x() + 0.5, spot.get().y(), spot.get().z() + 0.5, cross, tick);
    }

    /** Charges, moves and starts the cooldown; a move that fails gives the charge back. */
    private static Gate.Result chargeAndMove(ServerPlayer player, ItemStack mirror, ServerLevel dest, double x, double y, double z,
                                             boolean cross, long tick) {
        Config cfg = Config.INSTANCE;
        Charge charge = Charge.take(cfg, player, mirror, Cost.amount(cfg, cross));
        ServerLevel from = player.level();
        Vec3 origin = player.position();
        boolean moved;
        try {
            moved = teleporter.teleport(player, dest, x, y, z);
        } catch (RuntimeException e) {
            LumenMirror.LOGGER.error("Mirror teleport threw", e);
            moved = false;
        }
        if (!moved) {
            charge.rollback(player);
            return Gate.Result.FAILED;
        }
        cooldowns.set(player.getUUID(), tick);
        showCooldown(player); // after the move: a change of dimension gives the client a fresh player
        effects.accept(from, origin);
        effects.accept(dest, new Vec3(x, y, z));
        return Gate.Result.OK;
    }

    private static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text), true);
    }

    // ---- cost ------------------------------------------------------------------------------------------------

    /** What was taken, so a failed teleport can give it back exactly. */
    private record Charge(Config.CostMode mode, ItemStack stack, int damage, int level, float progress, int total) {
        static Charge take(Config cfg, ServerPlayer p, ItemStack stack, int amount) {
            Charge c = new Charge(cfg.mode(), stack, stack.isEmpty() ? 0 : stack.getDamageValue(), p.experienceLevel, p.experienceProgress,
                    p.totalExperience);
            switch (cfg.mode()) {
                case DURABILITY -> stack.setDamageValue(stack.getDamageValue()
                        + net.minecraft.world.item.enchantment.EnchantmentHelper.processDurabilityChange(p.level(), stack, amount)); // Unbreaking
                case XP -> p.giveExperienceLevels(-amount);
                case NONE -> { }
            }
            return c;
        }

        void rollback(ServerPlayer p) {
            switch (mode) {
                case DURABILITY -> stack.setDamageValue(damage);
                case XP -> {
                    p.setExperienceLevels(level);
                    p.experienceProgress = progress;
                    p.totalExperience = total;
                }
                case NONE -> { }
            }
        }
    }

    // ---- landing ---------------------------------------------------------------------------------------------

    private static Optional<SafeSpot.Pos> findSpot(ServerLevel level, Place p, int radius) {
        int x = (int) Math.floor(p.x());
        int y = (int) Math.floor(p.y());
        int z = (int) Math.floor(p.z());
        SafeSpot.Terrain t = (bx, by, bz) -> canStand(level, new BlockPos(bx, by, bz));
        return SafeSpot.find(t, x, y, z, radius, 4, level.getMinY() + 1, level.getMaxY() - 2);
    }

    private static boolean canStand(ServerLevel level, BlockPos feet) {
        if (!level.getWorldBorder().isWithinBounds(feet)) return false;
        return passable(level, feet) && passable(level, feet.above()) && floorOk(level, feet.below());
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getCollisionShape(level, pos).isEmpty() && s.getFluidState().isEmpty() && !dangerous(s);
    }

    private static boolean floorOk(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.isFaceSturdy(level, pos, Direction.UP) && !dangerous(s) && s.getFluidState().isEmpty();
    }

    private static boolean dangerous(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS)
                || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.COBWEB)
                || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.getFluidState().is(FluidTags.LAVA);
    }
}
