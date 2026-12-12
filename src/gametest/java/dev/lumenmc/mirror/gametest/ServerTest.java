package dev.lumenmc.mirror.gametest;

import dev.lumenmc.mirror.Config;
import dev.lumenmc.mirror.Cooldowns;
import dev.lumenmc.mirror.Gate;
import dev.lumenmc.mirror.MirrorService;
import dev.lumenmc.mirror.MirrorItems;
import dev.lumenmc.mirror.Place;
import dev.lumenmc.mirror.PlaceProvider;
import dev.lumenmc.mirror.PlaceProviders;
import dev.lumenmc.mirror.net.MirrorEntry;
import dev.lumenmc.mirror.save.MarkerService;
import dev.lumenmc.mirror.save.MarkerStore;
import dev.lumenmc.mirror.save.Outcome;
import dev.lumenmc.mirror.save.SaveBackends;
import dev.lumenmc.mirror.save.SavePlaceBackend;
import dev.lumenmc.mirror.save.SaveRequest;
import dev.lumenmc.mirror.save.SaveResult;
import dev.lumenmc.mirror.save.SaveService;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Direction;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Headless server test (./gradlew runServerTest). Drives the same methods the packet receiver calls, with a real ServerPlayer holding a
 * real mirror, and checks the item, the place rules, cooldown, cost (durability, XP), rollback and safe landing.
 */
public class ServerTest implements ModInitializer {
    private int ticks;
    private boolean failed;
    private MinecraftServer server;
    private ServerPlayer p;
    private final List<Place> places = new ArrayList<>();
    private int gy;

    @Override
    public void onInitialize() {
        if (!Boolean.getBoolean("lumenmirror.servertest")) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void check(boolean ok, String what) {
        System.out.println("[ServerTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) failed = true;
    }

    private void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        this.server = server;
        try {
            run();
        } catch (Throwable t) {
            t.printStackTrace();
            failed = true;
        }
        System.out.println("[ServerTest] " + (failed ? "FAILED" : "ALL OK"));
        server.halt(false);
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }

    private ItemStack mirror() {
        return p.getMainHandItem();
    }

    private Gate.Result go(String id) {
        return MirrorService.teleport(p, id);
    }

    private void giveMirror(int damage) {
        ItemStack s = MirrorItems.createMirror();
        s.setDamageValue(damage);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
    }

    private void reset() throws Exception {
        MirrorService.cooldowns().clear(p.getUUID());
        MirrorService.forget(p.getUUID());
        p.tickCount = 5000;
        p.setPos(0.5, gy, 0.5);
    }

    private void run() throws Exception {
        p = new ServerPlayer(server, server.overworld(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Tester"),
                net.minecraft.server.level.ClientInformation.createDefault());
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(), false));
        MirrorService.useCooldowns(new Cooldowns(Files.createTempDirectory("lumenmirror-test").resolve("cooldowns.json")));
        Config cfg = Config.INSTANCE;
        check(!cfg.panelConnection, "panel connection is off by default");
        cfg.panelConnection = true;
        cfg.cooldownSeconds = 0;
        cfg.combatSeconds = 0;
        for (int c : new int[]{0, 2, 3, 6}) server.overworld().getChunk(c, c);
        gy = server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, 40, 40);
        server.overworld().setBlock(new BlockPos(100, gy - 1, 100), Blocks.LAVA.defaultBlockState(), 3);

        places.add(new Place("home", "Home", "base", "minecraft:overworld", 40.5, gy, 40.5, true));
        places.add(new Place("farm", "Farm", "granja", "minecraft:overworld", 60.5, gy, 60.5, true));
        places.add(new Place("secret", "Secret", "base", "minecraft:overworld", 20.5, gy, 20.5, false));
        places.add(new Place("sky", "Sky", "otro", "minecraft:overworld", 80.5, 200, 80.5, true));
        places.add(new Place("lava", "Lava", "otro", "minecraft:overworld", 100.5, gy, 100.5, true));
        places.add(new Place("nether", "Nether", "proyecto", "minecraft:the_nether", 0.5, 70, 0.5, true));
        PlaceProviders.clearExternal();
        PlaceProviders.register(new PlaceProvider() {
            public List<Place> list() {
                return places;
            }

            public Optional<Place> get(String id) {
                return places.stream().filter(x -> x.id().equals(id)).findFirst();
            }
        });
        reset();

        // 1. no mirror in hand
        check(go("home") == Gate.Result.NO_ITEM, "no mirror in hand: refused");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        check(go("home") == Gate.Result.NO_ITEM, "another item in hand: refused");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, MirrorItems.createMirror());
        check(go("home") == Gate.Result.OK, "mirror in the offhand works");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        reset();

        // 2. the happy path
        giveMirror(0);
        check(go("home") == Gate.Result.OK, "teleport to home accepted");
        check(Math.abs(p.getX() - 40.5) < 0.01 && Math.abs(p.getZ() - 40.5) < 0.01 && Math.abs(p.getY() - gy) < 0.01, "player stands at home (" + p.getX() + "," + p.getY() + "," + p.getZ() + " gy=" + gy + ")");
        check(mirror().getDamageValue() == 1, "one durability point used");
        check(MirrorService.cooldowns().last(p.getUUID()) >= 0, "cooldown started");

        cooldownBarTests(cfg);

        // 3. bad ids and hidden places
        reset();
        giveMirror(0);
        check(go("nope") == Gate.Result.NO_PLACE, "unknown place id refused");
        check(go("secret") == Gate.Result.NO_PLACE, "mirror=false place refused");
        check(go("bad id!") == Gate.Result.NO_PLACE && go("") == Gate.Result.NO_PLACE && go("x".repeat(500)) == Gate.Result.NO_PLACE, "malformed ids refused");
        check(mirror().getDamageValue() == 0 && Math.abs(p.getX() - 0.5) < 0.01, "refusals charge nothing and move nothing");

        // 4. cooldown
        cfg.cooldownSeconds = 30;
        check(go("home") == Gate.Result.OK, "cooldown: first trip");
        check(go("farm") == Gate.Result.COOLDOWN, "cooldown: second trip refused");
        check(mirror().getDamageValue() == 1, "cooldown refusal charged nothing");
        long last = MirrorService.cooldowns().last(p.getUUID());
        MirrorService.useCooldowns(new Cooldowns(Files.createTempDirectory("lumenmirror-test2").resolve("c.json")));
        MirrorService.cooldowns().set(p.getUUID(), last);
        check(go("farm") == Gate.Result.COOLDOWN, "cooldown survives a reload of the store");
        cfg.cooldownSeconds = 0;

        // 5. unsafe destinations
        reset();
        giveMirror(0);
        check(go("sky") == Gate.Result.NO_SPOT, "spot in mid air refused");
        int radius = cfg.safeSearchRadius;
        cfg.safeSearchRadius = 0;
        Gate.Result lr = go("lava");
        check(lr == Gate.Result.NO_SPOT, "spot on lava refused (" + lr + ", block " + server.overworld().getBlockState(new BlockPos(100, gy - 1, 100)) + ")");
        cfg.safeSearchRadius = radius;
        check(mirror().getDamageValue() == 0 && MirrorService.cooldowns().last(p.getUUID()) < 0, "unsafe refusals charge nothing and start no cooldown");
        check(go("lava") == Gate.Result.OK, "lava place with a search radius lands next to it");
        check(server.overworld().getBlockState(p.blockPosition().below()).getFluidState().isEmpty(), "landing is not on lava");

        // 6. durability runs out: broken, then repaired
        reset();
        giveMirror(MirrorItems.DURABILITY - 2);
        check(go("home") == Gate.Result.OK && mirror().isBroken() == false && mirror().nextDamageWillBreak(), "last durability point used: mirror is now broken");
        MirrorService.cooldowns().clear(p.getUUID());
        check(go("farm") == Gate.Result.BROKEN, "broken mirror refused");
        check(MirrorItems.isMirror(mirror()), "broken mirror is not destroyed");
        check(mirror().isValidRepairItem(new ItemStack(Items.ENDER_PEARL)) && !mirror().isValidRepairItem(new ItemStack(Items.DIAMOND)),
                "anvil repair accepts the ingredient from the tag only");
        mirror().setDamageValue(0);
        check(go("farm") == Gate.Result.OK, "repaired mirror works again");

        // 6b. durability like an iron pickaxe, Unbreaking / Mending allowed, Unbreaking really saves points
        reset();
        giveMirror(0);
        check(mirror().getMaxDamage() == 250 && mirror().has(net.minecraft.core.component.DataComponents.ENCHANTABLE), "mirror: 250 durability (iron pickaxe) and enchantable");
        var ench = server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var unbreaking = ench.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING);
        var mending = ench.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING);
        var sharp = ench.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        check(unbreaking.value().isSupportedItem(mirror()) && mending.value().isSupportedItem(mirror()), "mirror: Unbreaking and Mending are supported");
        check(!sharp.value().isSupportedItem(mirror()), "mirror: other enchantments still refuse it");
        check(!unbreaking.value().isSupportedItem(new ItemStack(Items.COMPASS)) && !mending.value().isSupportedItem(new ItemStack(Items.COMPASS)), "a plain compass is untouched");
        mirror().enchant(unbreaking, 3);
        mirror().enchant(mending, 1);
        check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(unbreaking, mirror()) == 3, "mirror: Unbreaking III stays on it");
        cfg.cooldownSeconds = 0;
        int trips = 60;
        for (int i = 0; i < trips; i++) {
            MirrorService.cooldowns().clear(p.getUUID());
            go(i % 2 == 0 ? "farm" : "home");
        }
        check(mirror().getDamageValue() > 0 && mirror().getDamageValue() < trips * 3 / 4, "mirror: Unbreaking III saves durability (" + mirror().getDamageValue() + " used in " + trips + " trips)");
        // sneak + right click on a damaged mirror with Mending is left to LumenMending; otherwise it opens
        mirror().setDamageValue(5);
        p.setShiftKeyDown(true);
        check(dev.lumenmc.mirror.ItemUse.useItem(p, p.level(), InteractionHand.MAIN_HAND) == net.minecraft.world.InteractionResult.PASS, "mirror: sneaking with Mending and damage leaves the click to the mending mod");
        mirror().setDamageValue(0);
        check(dev.lumenmc.mirror.ItemUse.useItem(p, p.level(), InteractionHand.MAIN_HAND) != net.minecraft.world.InteractionResult.PASS, "mirror: sneaking but undamaged still opens it");
        p.setShiftKeyDown(false);
        mirror().setDamageValue(5);
        check(dev.lumenmc.mirror.ItemUse.useItem(p, p.level(), InteractionHand.MAIN_HAND) != net.minecraft.world.InteractionResult.PASS, "mirror: not sneaking opens it even when damaged");
        mirror().setDamageValue(0);
        var legacy = MirrorItems.createMirror();
        legacy.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 64);
        legacy.set(net.minecraft.core.component.DataComponents.DAMAGE, 10);
        legacy.remove(net.minecraft.core.component.DataComponents.ENCHANTABLE);
        MirrorItems.addCooldownGroup(legacy);
        check(legacy.getMaxDamage() == 250 && legacy.getDamageValue() == 10 && legacy.has(net.minecraft.core.component.DataComponents.ENCHANTABLE), "old 64-durability mirror is upgraded and keeps its damage");

        // 7. not enough durability for a cross-dimension trip, and it refuses before charging
        reset();
        giveMirror(MirrorItems.DURABILITY - 1 - 2);
        check(go("nether") == Gate.Result.NO_COST && mirror().getDamageValue() == MirrorItems.DURABILITY - 3, "cross-dimension costs extra: not enough, nothing charged");
        cfg.allowCrossDimension = false;
        check(go("nether") == Gate.Result.DIMENSION, "cross-dimension refused when turned off");
        cfg.allowCrossDimension = true;

        // 8. rollback when the move fails
        reset();
        giveMirror(10);
        MirrorService.Teleporter real = MirrorService.teleporter;
        MirrorService.teleporter = (pl, lvl, x, y, z) -> false;
        check(go("home") == Gate.Result.FAILED, "failed teleport reports FAILED");
        check(mirror().getDamageValue() == 10 && MirrorService.cooldowns().last(p.getUUID()) < 0, "failed teleport: durability given back, no cooldown");
        MirrorService.teleporter = (pl, lvl, x, y, z) -> {
            throw new IllegalStateException("boom");
        };
        check(go("home") == Gate.Result.FAILED && mirror().getDamageValue() == 10, "teleport that throws is rolled back too");
        cfg.costMode = "xp";
        p.setExperienceLevels(7);
        p.experienceProgress = 0.5f;
        int total = p.totalExperience;
        MirrorService.teleporter = (pl, lvl, x, y, z) -> false;
        check(go("home") == Gate.Result.FAILED && p.experienceLevel == 7 && p.experienceProgress == 0.5f && p.totalExperience == total,
                "failed teleport in xp mode: levels, progress and total restored");
        MirrorService.teleporter = real;
        cfg.costMode = "durability";

        // 9. XP mode
        reset();
        giveMirror(0);
        cfg.costMode = "xp";
        p.setExperienceLevels(5);
        check(go("home") == Gate.Result.OK, "xp mode: trip accepted");
        check(p.experienceLevel == 2 && mirror().getDamageValue() == 0, "xp mode: 3 levels charged, mirror not worn");
        MirrorService.cooldowns().clear(p.getUUID());
        check(go("farm") == Gate.Result.NO_COST && p.experienceLevel == 2, "xp mode: not enough levels refused, nothing charged");
        cfg.costMode = "none";
        check(go("farm") == Gate.Result.OK && p.experienceLevel == 2 && mirror().getDamageValue() == 0, "cost none: free trip");
        cfg.costMode = "durability";

        // 10. recent combat
        reset();
        giveMirror(0);
        cfg.combatSeconds = 10;
        p.setLastHurtMob(net.minecraft.world.entity.EntityTypes.COW.create(server.overworld(), EntitySpawnReason.COMMAND));
        check(go("home") == Gate.Result.COMBAT, "refused right after hitting a mob");
        p.tickCount += 400;
        check(go("home") == Gate.Result.OK, "allowed again after the combat window");
        cfg.combatSeconds = 0;

        // 11. riding a vehicle
        reset();
        giveMirror(0);
        var boat = net.minecraft.world.entity.EntityTypes.ACACIA_BOAT.create(server.overworld(), EntitySpawnReason.COMMAND);
        check(p.startRiding(boat, true, false), "test player can ride a boat");
        check(go("home") == Gate.Result.VEHICLE, "refused while riding a vehicle");
        p.stopRiding();
        check(go("home") == Gate.Result.OK, "allowed once off the vehicle");

        // 12. dead player
        reset();
        giveMirror(0);
        p.setHealth(0.0f);
        check(go("home") == Gate.Result.DEAD, "dead/dying player refused");

        // 13. the list sent to the client
        p = new ServerPlayer(server, server.overworld(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Tester2"),
                net.minecraft.server.level.ClientInformation.createDefault());
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(), false));
        reset();
        giveMirror(0);
        cfg.allowCrossDimension = false;
        var open = MirrorService.buildOpen(p);
        List<String> ids = open.entries().stream().map(MirrorEntry::placeId).toList();
        check(ids.containsAll(List.of("home", "farm", "sky", "lava", "nether")) && !ids.contains("secret"), "list has the mirror places and hides the others");
        check(open.entries().stream().filter(e -> e.placeId().equals("nether")).allMatch(e -> !e.reachable() && !e.reason().isEmpty()), "list marks the blocked dimension unreachable with a reason");
        check(open.entries().stream().filter(e -> e.placeId().equals("home")).allMatch(e -> e.reachable() && e.reason().isEmpty()), "list marks a reachable place");
        check(open.costMode().equals("durability") && open.cost() == 1 && open.usesLeft() == MirrorItems.DURABILITY - 1, "list carries cost and uses left");
        cfg.allowCrossDimension = true;

        // 14. packet entry point: replayed nonce and rate limit
        reset();
        giveMirror(0);
        MirrorService.handleRequest(p, "home", 100);
        MirrorService.handleRequest(p, "home", 100);
        check(mirror().getDamageValue() == 1, "a replayed nonce is ignored");
        reset();
        giveMirror(0);
        for (int i = 0; i < 12; i++) MirrorService.handleRequest(p, "home", 200 + i);
        check(mirror().getDamageValue() == 5, "rate limit lets 5 requests through per window (got " + mirror().getDamageValue() + ")");

        noModTests(cfg);
        ingredientTests();
        saveTests(cfg);
        homeTests(cfg);
        commandTests();
    }

    /** 0.5.0: the item cooldown bar, particles and sound. */
    private void cooldownBarTests(Config cfg) throws Exception {
        reset();
        cfg.cooldownSeconds = 30;
        ItemStack old = MirrorItems.createMirror();
        old.remove(net.minecraft.core.component.DataComponents.USE_COOLDOWN); // a mirror from 0.4.x
        p.setItemInHand(InteractionHand.MAIN_HAND, old);
        ItemStack compass = new ItemStack(Items.COMPASS);
        List<net.minecraft.world.phys.Vec3> shown = new ArrayList<>();
        var real = MirrorService.effects;
        MirrorService.effects = (level, at) -> {
            real.accept(level, at);
            shown.add(at);
        };
        check(go("home") == Gate.Result.OK, "bar: trip");
        MirrorService.effects = real;
        check(shown.size() == 2 && Math.abs(shown.get(0).x - 0.5) < 0.01 && Math.abs(shown.get(1).x - 40.5) < 0.01, "effects at the origin and the destination " + shown);
        check(p.getCooldowns().isOnCooldown(mirror()) && p.getCooldowns().isOnCooldown(MirrorItems.createMirror()), "bar: old and new mirrors are on cooldown");
        check(!p.getCooldowns().isOnCooldown(compass), "bar: ordinary compasses are not");
        // using it during the bar still reaches the mod, which explains the wait
        var cfgPanel = cfg.panelConnection;
        cfg.panelConnection = false;
        var used = p.gameMode.useItem(p, p.level(), mirror(), InteractionHand.MAIN_HAND);
        check(used != net.minecraft.world.InteractionResult.PASS && mirror().getDamageValue() == 1, "bar: using the mirror still answers (" + used + "), nothing charged");
        cfg.panelConnection = cfgPanel;
        check(MirrorService.buildOpen(p).cooldownLeft() > 0, "bar: the panel list still opens with the wait");
        // a relog: the bar is gone and comes back with what is left
        p.getCooldowns().removeCooldown(MirrorItems.COOLDOWN_GROUP);
        MirrorService.showCooldown(p);
        check(p.getCooldowns().isOnCooldown(mirror()), "bar: applied again on join");
        cfg.cooldownSeconds = 0;
        p.getCooldowns().removeCooldown(MirrorItems.COOLDOWN_GROUP);
        MirrorService.showCooldown(p);
        check(!p.getCooldowns().isOnCooldown(mirror()), "bar: no cooldown configured, no bar");
    }

    // ---- 0.3.0: nothing registered, vanilla items, chat fallback ---------------------------------------------

    private void noModTests(Config cfg) throws Exception {
        // no registry entry of ours anywhere: that is what keeps clients without the mod able to join
        List<String> found = new ArrayList<>();
        for (var reg : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
            for (var id : reg.keySet()) if (id.getNamespace().equals("lumenmirror")) found.add(reg.key().identifier() + " " + id);
        }
        check(found.isEmpty(), "no lumenmirror entry in any built-in registry " + found);
        check(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.Identifier.parse("lumenmirror:magic_mirror")).isEmpty()
                && net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.Identifier.parse("lumenmirror:place_marker")).isEmpty(), "no lumenmirror items in BuiltInRegistries.ITEM");

        // identification by custom_data
        ItemStack mir = MirrorItems.createMirror();
        check(mir.is(Items.COMPASS) && MirrorItems.isMirror(mir) && !MirrorItems.isMarker(mir), "the mirror is a vanilla compass marked by custom_data");
        check(mir.getMaxDamage() == MirrorItems.DURABILITY && mir.getMaxStackSize() == 1 && mir.isDamageableItem(), "a compass with max_damage is damageable and unstackable");
        check(!MirrorItems.isMirror(new ItemStack(Items.COMPASS)) && !MirrorItems.isMarker(new ItemStack(Items.ECHO_SHARD)), "plain compass / echo shard are not ours");
        ItemStack fake = new ItemStack(Items.COMPASS);
        fake.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(new net.minecraft.nbt.CompoundTag()));
        check(!MirrorItems.isMirror(fake), "compass with other custom_data is not ours");
        ItemStack mk = MirrorItems.createMarker(3);
        check(mk.is(Items.ECHO_SHARD) && MirrorItems.isMarker(mk) && mk.getCount() == 3 && mk.getMaxStackSize() == 16 && !MirrorItems.isMirror(mk), "the marker is a vanilla echo shard marked by custom_data");

        // the data pack recipe builds exactly the Java stack
        var holder = server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                net.minecraft.resources.Identifier.parse("lumenmirror:magic_mirror")));
        check(holder.isPresent(), "recipe lumenmirror:magic_mirror is loaded");
        if (holder.isPresent() && holder.get().value() instanceof net.minecraft.world.item.crafting.ShapedRecipe sr) {
            ItemStack e = new ItemStack(Items.ENDER_PEARL), d = new ItemStack(Items.DIAMOND), g = new ItemStack(Items.GLASS_PANE);
            ItemStack made = sr.assemble(net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(e, d, e, d, g, d, e, d, e)));
            check(ItemStack.isSameItemSameComponents(made, MirrorItems.createMirror()), "recipe result == MirrorItems.createMirror() (" + made.getComponentsPatch() + " vs " + mir.getComponentsPatch() + ")");
        } else check(false, "recipe is a shaped recipe");

        // using the mirror (no client channel on the test player: the chat fallback runs)
        reset();
        giveMirror(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMirror());
        var level = server.overworld();
        check(dev.lumenmc.mirror.ItemUse.useItem(p, level, InteractionHand.MAIN_HAND) == net.minecraft.world.InteractionResult.SUCCESS_SERVER, "right click with the mirror is handled by the use event");
        check(dev.lumenmc.mirror.ItemUse.useItem(p, level, InteractionHand.OFF_HAND) == net.minecraft.world.InteractionResult.PASS, "empty hand: event passes");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COMPASS));
        check(dev.lumenmc.mirror.ItemUse.useItem(p, level, InteractionHand.MAIN_HAND) == net.minecraft.world.InteractionResult.PASS, "a plain compass is left alone");
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMirror());
        BlockPos lode = new BlockPos(14, gy, 14);
        level.setBlock(lode, Blocks.LODESTONE.defaultBlockState(), 3);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(lode), Direction.UP, lode, false);
        check(dev.lumenmc.mirror.ItemUse.useBlock(p, level, InteractionHand.MAIN_HAND, hit) == net.minecraft.world.InteractionResult.SUCCESS_SERVER
                && mirror().get(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER) == null, "mirror on a lodestone: no vanilla compass link");
        BlockPos stone = new BlockPos(15, gy, 15);
        level.setBlock(stone, Blocks.STONE.defaultBlockState(), 3);
        var hit2 = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(stone), Direction.UP, stone, false);
        check(dev.lumenmc.mirror.ItemUse.useBlock(p, level, InteractionHand.MAIN_HAND, hit2) == net.minecraft.world.InteractionResult.PASS, "mirror on another block: passes");
        level.setBlock(lode, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(stone, Blocks.AIR.defaultBlockState(), 3);

        // the chat list: clickable for reachable places, hidden places absent, blocked ones not clickable
        reset();
        giveMirror(0);
        cfg.allowCrossDimension = false;
        List<net.minecraft.network.chat.Component> lines = dev.lumenmc.mirror.MirrorService.chatList(p);
        List<String> cmds = new ArrayList<>();
        StringBuilder all = new StringBuilder();
        for (var line : lines) {
            all.append(line.getString()).append('\n');
            for (var part : line.toFlatList(line.getStyle())) {
                if (part.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.RunCommand rc) cmds.add(rc.command());
            }
        }
        check(cmds.containsAll(List.of("/lumen mirror go home", "/lumen mirror go farm")), "chat list has clickable run_command lines " + cmds);
        check(!all.toString().contains("Secret") && !cmds.contains("/lumen mirror go secret"), "chat list hides places not marked for the mirror");
        check(!cmds.contains("/lumen mirror go nether") && all.toString().contains("Nether"), "blocked place is listed but not clickable");
        cfg.allowCrossDimension = true;

        // the internal command goes through the same rules
        reset();
        giveMirror(0);
        cfg.cooldownSeconds = 30;
        check(dev.lumenmc.mirror.MirrorService.handleCommand(p, "home") == Gate.Result.OK && mirror().getDamageValue() == 1, "command: trip works and costs durability");
        check(dev.lumenmc.mirror.MirrorService.handleCommand(p, "farm") == Gate.Result.COOLDOWN && mirror().getDamageValue() == 1, "command: cooldown applies");
        cfg.cooldownSeconds = 0;
        reset();
        check(dev.lumenmc.mirror.MirrorService.handleCommand(p, "secret") == Gate.Result.NO_PLACE, "command: hidden place refused");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COMPASS));
        check(dev.lumenmc.mirror.MirrorService.handleCommand(p, "home") == Gate.Result.NO_ITEM, "command: only works holding the mirror (plain compass refused)");
        giveMirror(MirrorItems.DURABILITY);
        check(dev.lumenmc.mirror.MirrorService.handleCommand(p, "home") == Gate.Result.BROKEN, "command: broken mirror refused");

        // dispatcher: /lumen mirror go parses for everybody, give is operator only
        var nameAndId = new net.minecraft.server.players.NameAndId(p.getGameProfile());
        server.getPlayerList().deop(nameAndId);
        reset();
        giveMirror(0);
        server.getCommands().getDispatcher().execute("lumen mirror go home", p.createCommandSourceStack());
        check(Math.abs(p.getX() - 40.5) < 0.01, "/lumen mirror go home through the dispatcher teleports");
        boolean refused = false;
        try {
            server.getCommands().getDispatcher().execute("lumen mirror give mirror", p.createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            refused = true;
        }
        check(refused, "/lumen mirror give is refused to a non-operator");
        server.getPlayerList().op(nameAndId);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        server.getCommands().getDispatcher().execute("lumen mirror give mirror", p.createCommandSourceStack());
        server.getCommands().getDispatcher().execute("lumen mirror give marker", p.createCommandSourceStack());
        int mirrors = 0, markers = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (MirrorItems.isMirror(st)) mirrors++;
            if (MirrorItems.isMarker(st)) markers += st.getCount();
        }
        check(mirrors == 1 && markers == 1, "operator /lumen mirror give mirror|marker works");
        p.getInventory().clearContent();

        // marker: ignores plain echo shards, does not take over containers
        MarkerService.useStore(new MarkerStore(Files.createTempDirectory("lumenmirror-markers0").resolve("m.json")));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ECHO_SHARD));
        check(dev.lumenmc.mirror.ItemUse.useBlock(p, level, InteractionHand.MAIN_HAND, hit2) == net.minecraft.world.InteractionResult.PASS, "plain echo shard: passes");
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMarker(1));
        BlockPos chest = new BlockPos(16, gy, 16);
        level.setBlock(chest, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        var hit3 = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(chest), Direction.UP, chest, false);
        check(dev.lumenmc.mirror.ItemUse.useBlock(p, level, InteractionHand.MAIN_HAND, hit3) == net.minecraft.world.InteractionResult.PASS, "marker on a crafting table: the table still opens");
        level.setBlock(chest, Blocks.AIR.defaultBlockState(), 3);
        server.getPlayerList().deop(nameAndId);
        p.getInventory().clearContent();

        // anvil: broken mirror + ender pearls repairs, other materials do not
        giveMirror(MirrorItems.DURABILITY);
        var anvil = new net.minecraft.world.inventory.AnvilMenu(77, p.getInventory());
        anvil.getSlot(0).set(mirror().copy());
        anvil.getSlot(1).set(new ItemStack(Items.ENDER_PEARL, 5));
        anvil.slotsChanged(null);
        ItemStack res = anvil.getSlot(2).getItem();
        check(MirrorItems.isMirror(res) && res.getDamageValue() == 0, "anvil: broken mirror + 5 ender pearls -> repaired (damage " + res.getDamageValue() + ")");
        anvil.getSlot(1).set(new ItemStack(Items.DIAMOND, 4));
        anvil.slotsChanged(null);
        check(anvil.getSlot(2).getItem().isEmpty(), "anvil: diamonds do not repair the mirror");
        anvil.getSlot(1).set(new ItemStack(Items.COMPASS));
        anvil.slotsChanged(null);
        check(anvil.getSlot(2).getItem().isEmpty(), "anvil: a plain compass does not repair the mirror (got " + anvil.getSlot(2).getItem() + ")");
        anvil.getSlot(1).set(mirror().copy());
        anvil.slotsChanged(null);
        check(MirrorItems.isMirror(anvil.getSlot(2).getItem()), "anvil: two mirrors still combine and keep being a mirror");
        anvil.getSlot(1).set(ItemStack.EMPTY);
        anvil.slotsChanged(null);
        // a plain compass in the anvil is not affected by the rule
        anvil.getSlot(0).set(new ItemStack(Items.COMPASS));
        anvil.slotsChanged(null);
        check(anvil.getSlot(2).getItem().isEmpty(), "anvil: plain compass alone gives nothing (rule only touches mirrors)");
        // crafting grid: two damaged mirrors cannot make a free mirror out of nothing, a mirror + plain compass never matches
        var items = new ItemStack[]{mirror().copy(), new ItemStack(Items.COMPASS)};
        var input = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(items[0], items[1]));
        var rm = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, server.overworld());
        check(rm.isEmpty() || !MirrorItems.isMirror(rm.get().value().assemble(input)), "crafting: mirror + plain compass gives no mirror");
        p.getInventory().clearContent();
        reset();
    }

    // ---- 0.3.2: our items are never a vanilla ingredient ----------------------------------------------------

    /** Puts the grid into a real menu (result slot 0, grid from slot 1) and returns what the result slot offers. */
    private static ItemStack craft(net.minecraft.world.inventory.AbstractContainerMenu menu, ItemStack... grid) {
        for (int i = 0; i < grid.length; i++) menu.getSlot(1 + i).set(grid[i].copy());
        ItemStack out = menu.getSlot(0).getItem().copy();
        for (int i = 0; i < grid.length; i++) menu.getSlot(1 + i).set(ItemStack.EMPTY);
        return out;
    }

    /** Fills a real crafter block, fires it, and tells whether the grid is still intact. */
    private boolean crafterKeeps(ItemStack... grid) {
        var level = server.overworld();
        BlockPos pos = new BlockPos(20, gy + 3, 24);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.CRAFTER.defaultBlockState(), 3);
        var be = (net.minecraft.world.level.block.entity.CrafterBlockEntity) level.getBlockEntity(pos);
        for (int i = 0; i < grid.length; i++) be.setItem(i, grid[i].copy());
        level.getBlockState(pos).tick(level, pos, level.getRandom());
        boolean intact = true;
        for (int i = 0; i < grid.length; i++) intact &= ItemStack.matches(be.getItem(i), grid[i]);
        be.clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        return intact;
    }

    private static ItemStack[] ring(ItemStack outer, ItemStack center) {
        return new ItemStack[]{outer, outer, outer, outer, center, outer, outer, outer, outer};
    }

    private void ingredientTests() {
        var level = server.overworld();
        BlockPos pos = new BlockPos(20, gy, 20);
        level.setBlock(pos, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        var table = new net.minecraft.world.inventory.CraftingMenu(78, p.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(level, pos));
        ItemStack paper = new ItemStack(Items.PAPER), shard = new ItemStack(Items.ECHO_SHARD), compass = new ItemStack(Items.COMPASS);
        ItemStack mir = MirrorItems.createMirror(), mark = MirrorItems.createMarker(1);
        ItemStack worn = MirrorItems.createMirror();
        worn.setDamageValue(40);

        // controls: the same recipes with plain items work, so the refusals below mean something
        check(craft(table, ring(paper, compass)).is(Items.MAP), "table: plain compass still makes a map");
        check(craft(table, ring(shard, compass)).is(Items.RECOVERY_COMPASS), "table: plain items still make a recovery compass");
        check(!crafterKeeps(ring(paper, compass)), "crafter: plain compass is still crafted into a map");

        check(craft(table, ring(paper, mir)).isEmpty(), "table: the mirror is not a map ingredient");
        check(craft(table, ring(shard, mir)).isEmpty(), "table: the mirror is not a recovery compass ingredient");
        check(craft(table, ring(mark, compass)).isEmpty(), "table: the marker is not a recovery compass ingredient");
        check(craft(table, worn, worn).isEmpty(), "table: two mirrors are not grid-repaired (the anvil does that)");
        check(craft(p.inventoryMenu, worn, worn).isEmpty(), "2x2: two mirrors are not grid-repaired");
        check(crafterKeeps(ring(paper, mir)), "crafter: the mirror is not consumed");
        check(crafterKeeps(ring(mark, compass)), "crafter: the marker is not consumed");
        check(crafterKeeps(worn, worn), "crafter: two mirrors are not consumed");

        // the recipe that creates the mirror uses plain items and keeps working
        ItemStack e = new ItemStack(Items.ENDER_PEARL), d = new ItemStack(Items.DIAMOND), g = new ItemStack(Items.GLASS_PANE);
        check(MirrorItems.isMirror(craft(table, e, d, e, d, g, d, e, d, e)), "table: the Magic Mirror recipe still works");
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

        // villagers: the cartographer takes a compass, never the mirror
        ItemStack emerald = new ItemStack(Items.EMERALD);
        var sell = new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.COMPASS), emerald, 12, 1, 0.05f);
        var map = new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.EMERALD),
                Optional.of(new net.minecraft.world.item.trading.ItemCost(Items.COMPASS)), new ItemStack(Items.MAP), 12, 1, 0.05f);
        var shards = new net.minecraft.world.item.trading.MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.ECHO_SHARD), emerald, 12, 1, 0.05f);
        check(sell.satisfiedBy(compass, ItemStack.EMPTY) && map.satisfiedBy(emerald, compass), "trade: plain compass still pays");
        check(!sell.take(mir.copy(), ItemStack.EMPTY) && !map.take(emerald.copy(), mir.copy()), "trade: the mirror does not pay");
        check(!shards.take(mark.copy(), ItemStack.EMPTY), "trade: the marker does not pay");
    }

    // ---- fase 2: guardar lugares y marcadores ---------------------------------------------------------------

    /** A backend that records what it gets and answers what the test says. */
    private static final class FakeBackend implements SavePlaceBackend {
        final List<SaveRequest> calls = new ArrayList<>();
        SaveResult answer = SaveResult.CREATED;
        boolean available = true;
        boolean explode;

        public boolean available() {
            return available;
        }

        public CompletableFuture<SaveResult> create(SaveRequest r) {
            calls.add(r);
            if (explode) return CompletableFuture.failedFuture(new IllegalStateException("boom"));
            return CompletableFuture.completedFuture(answer);
        }
    }

    private Outcome save(String name, String cat, String note) throws Exception {
        return SaveService.saveHere(p, name, cat, note).get();
    }

    private int markerItems() {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (MirrorItems.isMarker(st)) n += st.getCount();
        }
        return n;
    }

    private void saveTests(Config cfg) throws Exception {
        FakeBackend fake = new FakeBackend();
        SaveBackends.use(fake);
        SaveService.hop = srv -> Runnable::run;
        cfg.saveButtonEnabled = true;
        cfg.placeMarkerEnabled = true;
        reset();
        giveMirror(0);
        p.setPos(12.7, gy, -7.2);
        var nameAndId = new net.minecraft.server.players.NameAndId(p.getGameProfile());

        // 15. any player may save; with savingOpsOnly a non-operator is refused, without calling the backend
        check(!SaveService.isAdmin(p), "test player is not an operator at first");
        check(SaveService.canEdit(p), "non-operator gets the save button by default");
        check(save("Mio", "base", null).ok() && fake.calls.size() == 1, "non-operator saves by default");
        fake.calls.clear();
        cfg.savingOpsOnly = true;
        check(!SaveService.canEdit(p), "non-operator does not get the save button");
        Outcome o = save("Casa", "base", "x");
        check(!o.ok() && fake.calls.isEmpty(), "non-operator save refused without calling the backend (" + o.message() + ")");

        check(!MarkerService.begin(p, new BlockPos(5, gy - 1, 5), Direction.UP, false).ok(), "savingOpsOnly: a non-operator cannot start a marker");

        // 16. operator saves where they stand
        server.getPlayerList().op(nameAndId);
        check(SaveService.isAdmin(p), "op gives permission level 2");
        check(SaveService.canEdit(p), "operator gets the save button");
        o = save("  Casa ñandú ", "BASE", " cerca ");
        check(o.ok() && o.result() == SaveResult.CREATED && o.message().contains("Casa ñandú"), "operator save accepted: " + o.message());
        SaveRequest r = fake.calls.get(0);
        check(r.dimension().equals("minecraft:overworld") && r.x() == 12 && r.z() == -8 && r.y() == p.blockPosition().getY(),
                "position and dimension come from the player (" + r.x() + "," + r.y() + "," + r.z() + ")");
        check(r.name().equals("Casa ñandú") && r.category().equals("base") && "cerca".equals(r.note()) && r.source().equals("game")
                && r.sourceRef() == null && r.playerName().equals("Tester2") && r.playerUuid().equals(p.getUUID()), "request carries trimmed input, source game, null ref, player identity");

        // 17. validation: nothing reaches the backend
        int calls = fake.calls.size();
        check(!save("", "base", null).ok() && !save("x".repeat(61), "base", null).ok(), "empty / too long name refused");
        check(!save("ok", "granja", null).ok() && !save("ok", null, null).ok(), "category other than base/otro refused");
        check(!save("ok", "base", "n".repeat(301)).ok(), "note over 300 refused");
        check(fake.calls.size() == calls, "invalid input never calls the backend");

        // 18. no mirror, switch off
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(!save("ok", "base", null).ok() && fake.calls.size() == calls, "no mirror in hand: refused");
        giveMirror(0);
        cfg.saveButtonEnabled = false;
        check(!save("ok", "base", null).ok() && !SaveService.canEdit(p) && fake.calls.size() == calls, "saveButtonEnabled=false: refused and no button");
        cfg.saveButtonEnabled = true;

        // 19. every backend result maps to a message, in both languages
        for (SaveResult res : SaveResult.values()) {
            fake.answer = res;
            o = save("Casa", "otro", null);
            check(o.ok() == res.success() && o.result() == res && !o.message().isEmpty() && !o.message().startsWith("lumenmirror."),
                    "result " + res + " -> ok=" + o.ok() + " '" + o.message() + "'");
        }
        fake.answer = SaveResult.NAME_TAKEN;
        check(SaveService.message("es_ar", SaveResult.NAME_TAKEN, "Casa").equals("Ya existe un lugar llamado \"Casa\""), "messages follow the client language");

        // 20. backend gone, backend failing
        fake.answer = SaveResult.CREATED;
        fake.available = false;
        o = save("Casa", "base", null);
        check(!o.ok() && o.result() == null && !SaveService.canEdit(p), "backend unavailable: refused, no button");
        fake.available = true;
        fake.explode = true;
        o = save("Casa", "base", null);
        check(!o.ok() && o.result() == SaveResult.UNAVAILABLE, "a failing backend answers UNAVAILABLE");
        fake.explode = false;
        SaveBackends.use(null);
        check(!SaveService.canEdit(p) && !save("Casa", "base", null).ok(), "no backend installed: refused");
        SaveBackends.use(fake);

        // 21. place markers
        MarkerService.useStore(new MarkerStore(Files.createTempDirectory("lumenmirror-markers").resolve("m.json")));
        var level = server.overworld();
        BlockPos ground = new BlockPos(5, gy - 1, 5);
        BlockPos spot = ground.above();
        level.setBlock(spot, Blocks.AIR.defaultBlockState(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMarker(2));
        server.getPlayerList().deop(nameAndId);
        check(!MarkerService.begin(p, ground, Direction.UP, false).ok(), "savingOpsOnly: non-operator marker refused");
        server.getPlayerList().op(nameAndId);
        cfg.placeMarkerEnabled = false;
        check(!MarkerService.begin(p, ground, Direction.UP, false).ok(), "placeMarkerEnabled=false: refused");
        cfg.placeMarkerEnabled = true;
        fake.calls.clear();
        fake.answer = SaveResult.CREATED;

        var begin = MarkerService.begin(p, ground, Direction.UP, false);
        check(begin.ok() && level.getBlockState(spot).isAir(), "begin ok and nothing placed before the dialog answers");
        o = MarkerService.confirm(p, "Granja X", "otro", "n", begin.nonce() + 1).get();
        check(!o.ok() && level.getBlockState(spot).isAir() && fake.calls.isEmpty(), "wrong nonce: refused, nothing placed");
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        o = MarkerService.confirm(p, "", "otro", null, begin.nonce()).get();
        check(!o.ok() && level.getBlockState(spot).isAir() && fake.calls.isEmpty(), "invalid name: refused, nothing placed");
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        o = MarkerService.confirm(p, "Granja X", "otro", "n", begin.nonce()).get();
        check(o.ok() && level.getBlockState(spot).is(Blocks.LODESTONE), "marker confirmed: lodestone placed (" + o.message() + ")");
        check(p.getMainHandItem().getCount() == 1, "one marker item consumed");
        var marker = MarkerService.store().get("minecraft:overworld", 5, gy, 5);
        check(marker != null && marker.name().equals("Granja X") && marker.category().equals("otro"), "marker remembered in the store");
        SaveRequest mr = fake.calls.get(0);
        check(mr.source().equals("block") && mr.sourceRef().equals("minecraft:overworld:5," + gy + ",5") && mr.x() == 5 && mr.y() == gy + 1 && mr.z() == 5
                && mr.dimension().equals("minecraft:overworld"), "backend got source block and the position as stable ref");
        o = MarkerService.confirm(p, "Granja X", "otro", "n", begin.nonce()).get();
        check(!o.ok() && fake.calls.size() == 1, "a nonce cannot be used twice");

        // 22. backend refuses: the block and the marker are undone, the item comes back
        BlockPos ground2 = new BlockPos(8, gy - 1, 5);
        BlockPos spot2 = ground2.above();
        fake.answer = SaveResult.NAME_TAKEN;
        begin = MarkerService.begin(p, ground2, Direction.UP, false);
        o = MarkerService.confirm(p, "Granja X", "otro", null, begin.nonce()).get();
        check(!o.ok() && o.result() == SaveResult.NAME_TAKEN && level.getBlockState(spot2).isAir()
                && MarkerService.store().get("minecraft:overworld", 8, gy, 5) == null, "refused by the panel: lodestone and marker removed");
        check(markerItems() == 1, "refused by the panel: the item is given back (items " + markerItems() + ")");
        fake.answer = SaveResult.CREATED;

        // 23. breaking
        server.getPlayerList().deop(nameAndId);
        boolean allowed = MarkerService.onBreak(p, level, spot, level.getBlockState(spot));
        check(!allowed && level.getBlockState(spot).is(Blocks.LODESTONE) && MarkerService.store().get("minecraft:overworld", 5, gy, 5) != null,
                "savingOpsOnly: non-operator cannot break a marker");
        cfg.savingOpsOnly = false;
        var other = new MarkerStore.Marker("minecraft:overworld", 5, gy, 5, "Granja X", "otro", UUID.randomUUID().toString(), "Otro");
        var mine = MarkerService.store().get("minecraft:overworld", 5, gy, 5);
        MarkerService.store().put(other);
        check(!MarkerService.onBreak(p, level, spot, level.getBlockState(spot)) && level.getBlockState(spot).is(Blocks.LODESTONE), "another player's marker stays");
        MarkerService.store().put(mine);
        cfg.savingOpsOnly = true;
        level.setBlock(new BlockPos(9, gy, 9), Blocks.LODESTONE.defaultBlockState(), 3);
        check(MarkerService.onBreak(p, level, new BlockPos(9, gy, 9), Blocks.LODESTONE.defaultBlockState()), "an ordinary lodestone breaks normally");
        server.getPlayerList().op(nameAndId);
        int before = markerItems();
        allowed = MarkerService.onBreak(p, level, spot, level.getBlockState(spot));
        check(!allowed && level.getBlockState(spot).isAir() && MarkerService.store().get("minecraft:overworld", 5, gy, 5) == null,
                "operator breaks the marker: block and local marker removed, vanilla break cancelled");
        check(markerItems() == before + 1 && fake.calls.size() == 2, "operator gets the item back and nothing is sent to the panel");

        // 24. a marker whose block vanished is forgotten
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        MarkerService.confirm(p, "Temp", "base", null, begin.nonce()).get();
        check(MarkerService.store().get("minecraft:overworld", 5, gy, 5) != null, "second marker placed");
        level.setBlock(spot, Blocks.AIR.defaultBlockState(), 3);
        MarkerService.cleanup(server);
        check(MarkerService.store().get("minecraft:overworld", 5, gy, 5) == null, "cleanup forgets a marker whose block is gone");
        MarkerService.store().put(new MarkerStore.Marker("Not A Dimension!", 0, 0, 0, "bad", "base", "u", "n"));
        try {
            MarkerService.cleanup(server);
            check(true, "cleanup survives a marker with an invalid dimension id");
        } catch (RuntimeException e) {
            check(false, "cleanup threw on an invalid dimension id: " + e);
        }
        MarkerService.store().remove("Not A Dimension!", 0, 0, 0);
        anyPlayerMarkerTests(cfg, fake, ground, spot, nameAndId);
        SaveBackends.use(null);
    }

    /** 0.4.0: markers in the hands of a player who is not an operator. */
    private void anyPlayerMarkerTests(Config cfg, FakeBackend fake, BlockPos ground, BlockPos spot,
                                      net.minecraft.server.players.NameAndId nameAndId) throws Exception {
        var level = server.overworld();
        cfg.savingOpsOnly = false;
        server.getPlayerList().deop(nameAndId);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMarker(2));
        fake.calls.clear();

        // the spot already has a place with other data: ADMIN_REQUIRED, said clearly, nothing lost
        fake.answer = SaveResult.ADMIN_REQUIRED;
        var begin = MarkerService.begin(p, ground, Direction.UP, false);
        Outcome o = MarkerService.confirm(p, "Otra", "base", null, begin.nonce()).get();
        check(!o.ok() && o.message().contains("only an operator can change it") && level.getBlockState(spot).isAir() && markerItems() == 2,
                "non-operator ADMIN_REQUIRED: clear message, marker undone, item back (" + o.message() + ")");
        o = save("Otra", "base", null);
        check(!o.message().contains("marker spot"), "ADMIN_REQUIRED without a marker reference does not talk about markers");

        // place and remove your own
        fake.answer = SaveResult.CREATED;
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        o = MarkerService.confirm(p, "Mia", "base", null, begin.nonce()).get();
        check(o.ok() && level.getBlockState(spot).is(Blocks.LODESTONE) && markerItems() == 1, "non-operator places a marker");
        MarkerService.onBreak(p, level, spot, level.getBlockState(spot));
        check(level.getBlockState(spot).isAir() && markerItems() == 2, "and can remove their own");

        // removed while the panel is still answering, then refused: the item comes back once, not twice
        var slow = new CompletableFuture<SaveResult>();
        SaveBackends.use(new SavePlaceBackend() {
            public boolean available() {
                return true;
            }

            public CompletableFuture<SaveResult> create(SaveRequest r) {
                return slow;
            }
        });
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        var pending = MarkerService.confirm(p, "Lenta", "base", null, begin.nonce());
        MarkerService.onBreak(p, level, spot, level.getBlockState(spot));
        slow.complete(SaveResult.NAME_TAKEN);
        pending.get();
        check(markerItems() == 2, "broken during the save: no duplicated marker (items " + markerItems() + ")");
        SaveBackends.use(fake);

        // spawn protection / adventure: no block set by the back door
        p.getAbilities().mayBuild = false;
        check(!MarkerService.begin(p, ground, Direction.UP, false).ok(), "a player who may not build cannot place a marker");
        p.getAbilities().mayBuild = true;
        p.getInventory().clearContent();
        server.getPlayerList().op(nameAndId);
    }

    // ---- 0.4.0: panel connection off -----------------------------------------------------------------------

    private net.minecraft.server.level.ServerLevel movedTo;
    private net.minecraft.world.phys.Vec3 movedPos;

    private MirrorService.HomeTrip home() throws Exception {
        MirrorService.cooldowns().clear(p.getUUID());
        movedTo = null;
        movedPos = null;
        return MirrorService.teleportHome(p);
    }

    private void respawnAt(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos) {
        p.setRespawnPosition(new ServerPlayer.RespawnConfig(net.minecraft.world.level.storage.LevelData.RespawnData.of(dim, pos, 0f, 0f), false), false);
    }

    private boolean atWorldSpawn() {
        var spawn = server.overworld().getRespawnData().pos();
        return movedTo == server.overworld() && Math.abs(movedPos.x - spawn.getX()) < 32 && Math.abs(movedPos.z - spawn.getZ()) < 32;
    }

    private boolean near(BlockPos pos) {
        return movedPos != null && movedPos.distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos)) < 3.5;
    }

    private void homeTests(Config cfg) throws Exception {
        cfg.panelConnection = false;
        int[] asked = {0};
        PlaceProviders.clearExternal();
        PlaceProviders.register(new PlaceProvider() {
            public List<Place> list() {
                asked[0]++;
                return places;
            }

            public Optional<Place> get(String id) {
                asked[0]++;
                return places.stream().filter(x -> x.id().equals(id)).findFirst();
            }
        });
        reset();
        giveMirror(0);
        check(go("home") == Gate.Result.NO_PLACE && mirror().getDamageValue() == 0, "off: a place trip is refused and charges nothing");
        check(MirrorService.denial(p, Gate.Result.NO_PLACE, "home").contains("respawn point"), "off: the refusal says why");
        check(MirrorService.buildOpen(p).entries().isEmpty(), "off: the list is empty");

        MirrorService.Teleporter real = MirrorService.teleporter;
        MirrorService.teleporter = (pl, lvl, x, y, z) -> {
            movedTo = lvl;
            movedPos = new net.minecraft.world.phys.Vec3(x, y, z);
            return true;
        };
        var level = server.overworld();

        // no respawn point: world spawn, with a warning
        p.setRespawnPosition(null, false);
        var t = home();
        check(t.result() == Gate.Result.OK && t.fallback() && t.message().contains("world spawn") && atWorldSpawn(),
                "no respawn point: world spawn with a warning (" + t + " " + movedPos + ")");
        check(mirror().getDamageValue() == 1 && MirrorService.cooldowns().last(p.getUUID()) >= 0, "direct trip costs durability and starts the cooldown");

        // bed
        BlockPos head = new BlockPos(48, gy, 48);
        var bed = Blocks.BED.white().defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
        level.setBlock(head.north(), bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 18);
        level.setBlock(head, bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 18);
        respawnAt(net.minecraft.world.level.Level.OVERWORLD, head);
        giveMirror(0);
        t = home();
        check(t.result() == Gate.Result.OK && !t.fallback() && movedTo == level && near(head), "bed: lands next to it (" + t + " " + movedPos + ")");

        // blocked bed: world spawn
        List<BlockPos> walls = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(head.offset(-3, 0, -4), head.offset(3, 2, 3))) {
            if (level.getBlockState(b).isAir()) {
                walls.add(b.immutable());
                level.setBlock(b, Blocks.STONE.defaultBlockState(), 18);
            }
        }
        t = home();
        check(t.result() == Gate.Result.OK && t.fallback() && t.message().contains("blocked") && atWorldSpawn(), "blocked bed: world spawn with a warning (" + t + " " + movedPos + ")");
        walls.forEach(b -> level.setBlock(b, Blocks.AIR.defaultBlockState(), 18));

        // missing bed: world spawn, the saved respawn point is left alone
        level.setBlock(head, Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(head.north(), Blocks.AIR.defaultBlockState(), 18);
        t = home();
        check(t.result() == Gate.Result.OK && t.fallback() && atWorldSpawn() && p.getRespawnConfig() != null, "missing bed: world spawn, respawn point kept");

        // respawn anchor in the nether: other dimension cost, no charge used
        var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        BlockPos anchor = new BlockPos(8, 70, 8);
        for (BlockPos b : BlockPos.betweenClosed(anchor.offset(-2, -1, -2), anchor.offset(2, 3, 2))) {
            nether.setBlock(b, (b.getY() < anchor.getY() ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState(), 18);
        }
        var charged = Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE, 2);
        nether.setBlock(anchor, charged, 18);
        respawnAt(net.minecraft.world.level.Level.NETHER, anchor);
        giveMirror(0);
        t = home();
        check(t.result() == Gate.Result.OK && !t.fallback() && movedTo == nether && near(anchor), "anchor: lands next to it in the nether (" + t + " " + movedPos + ")");
        check(nether.getBlockState(anchor).getValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE) == 2, "anchor: no charge used");
        check(mirror().getDamageValue() == 3, "anchor: cross-dimension durability cost");
        cfg.allowCrossDimension = false;
        t = home();
        check(t.result() == Gate.Result.DIMENSION && movedTo == null && mirror().getDamageValue() == 3, "off: cross-dimension rule applies");
        cfg.allowCrossDimension = true;
        giveMirror(MirrorItems.DURABILITY - 3);
        t = home();
        check(t.result() == Gate.Result.NO_COST && movedTo == null && mirror().getDamageValue() == MirrorItems.DURABILITY - 3, "off: not enough durability refused");
        nether.setBlock(anchor, charged.setValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE, 0), 18);
        giveMirror(0);
        t = home();
        check(t.result() == Gate.Result.OK && t.fallback() && movedTo == level, "empty anchor: world spawn");

        // the other rules
        giveMirror(0);
        cfg.cooldownSeconds = 30;
        check(home().result() == Gate.Result.OK && MirrorService.teleportHome(p).result() == Gate.Result.COOLDOWN && mirror().getDamageValue() == 1, "off: cooldown applies");
        cfg.cooldownSeconds = 0;
        cfg.combatSeconds = 10;
        p.setLastHurtMob(net.minecraft.world.entity.EntityTypes.COW.create(level, EntitySpawnReason.COMMAND));
        check(home().result() == Gate.Result.COMBAT, "off: combat applies");
        p.tickCount += 400;
        cfg.combatSeconds = 0;
        giveMirror(MirrorItems.DURABILITY);
        check(home().result() == Gate.Result.BROKEN, "off: broken mirror refused");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(home().result() == Gate.Result.NO_ITEM, "off: needs the mirror");

        // using the item goes straight there
        MirrorService.forget(p.getUUID());
        MirrorService.cooldowns().clear(p.getUUID());
        giveMirror(0);
        movedTo = null;
        dev.lumenmc.mirror.ItemUse.useItem(p, level, InteractionHand.MAIN_HAND);
        check(movedTo != null && mirror().getDamageValue() == 1, "off: right click teleports directly");
        MirrorService.teleporter = real;

        // nothing saved: no button, no save, marker refused and kept
        FakeBackend fake = new FakeBackend();
        SaveBackends.use(fake);
        var nameAndId = new net.minecraft.server.players.NameAndId(p.getGameProfile());
        server.getPlayerList().op(nameAndId);
        giveMirror(0);
        Outcome o = save("Casa", "base", null);
        check(!SaveService.canEdit(p) && !o.ok() && o.message().contains("panel connection") && fake.calls.isEmpty(), "off: saving refused with a clear message");
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, MirrorItems.createMarker(2));
        BlockPos ground = new BlockPos(5, gy - 1, 5);
        var begin = MarkerService.begin(p, ground, Direction.UP, false);
        check(!begin.ok() && begin.error().contains("panel connection") && markerItems() == 2 && level.getBlockState(ground.above()).isAir(), "off: marker refused, nothing consumed");
        cfg.panelConnection = true;
        begin = MarkerService.begin(p, ground, Direction.UP, false);
        cfg.panelConnection = false;
        o = MarkerService.confirm(p, "Casa", "base", null, begin.nonce()).get();
        check(!o.ok() && markerItems() == 2 && level.getBlockState(ground.above()).isAir() && fake.calls.isEmpty(), "turned off while the dialog was open: nothing placed or consumed");
        check(asked[0] == 0, "off: the place provider is never asked (" + asked[0] + ")");
        server.getPlayerList().deop(nameAndId);
        p.getInventory().clearContent();
        SaveBackends.use(null);
    }

    private int command(String line) {
        try {
            return server.getCommands().getDispatcher().execute(line, p.createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return -1;
        }
    }

    private void commandTests() throws Exception {
        var path = Config.path();
        var nameAndId = new net.minecraft.server.players.NameAndId(p.getGameProfile());
        server.getPlayerList().deop(nameAndId);
        check(command("lumen mirror panel on") == -1 && command("lumen mirror reload") == -1, "panel / reload are refused to a non-operator");
        server.getPlayerList().op(nameAndId);
        check(command("lumen mirror panel on") == 1 && Config.INSTANCE.panelConnection && Files.readString(path).contains("\"panelConnection\": true"), "/lumen mirror panel on is applied and saved");
        check(command("lumen mirror panel off") == 1 && !Config.INSTANCE.panelConnection, "/lumen mirror panel off");
        Files.writeString(path, "{\"panelConnection\": true, \"cooldownSeconds\": 7}");
        check(command("lumen mirror reload") == 1 && Config.INSTANCE.panelConnection && Config.INSTANCE.cooldownSeconds == 7, "/lumen mirror reload reads the file");
        Files.writeString(path, "{broken");
        check(command("lumen mirror reload") == 0 && command("lumen mirror panel off") == 0 && Config.INSTANCE.panelConnection
                && Files.readString(path).equals("{broken"), "broken config: nothing changes and the file is not overwritten");
        server.getPlayerList().deop(nameAndId);
    }
}
