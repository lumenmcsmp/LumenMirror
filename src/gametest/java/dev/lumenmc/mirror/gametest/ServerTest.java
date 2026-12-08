package dev.lumenmc.mirror.gametest;

import dev.lumenmc.mirror.Config;
import dev.lumenmc.mirror.Cooldowns;
import dev.lumenmc.mirror.Gate;
import dev.lumenmc.mirror.MirrorService;
import dev.lumenmc.mirror.ModItems;
import dev.lumenmc.mirror.Place;
import dev.lumenmc.mirror.PlaceProvider;
import dev.lumenmc.mirror.PlaceProviders;
import dev.lumenmc.mirror.net.MirrorEntry;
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
        ItemStack s = new ItemStack(ModItems.MAGIC_MIRROR);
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
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.MAGIC_MIRROR));
        check(go("home") == Gate.Result.OK, "mirror in the offhand works");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        reset();

        // 2. the happy path
        giveMirror(0);
        check(go("home") == Gate.Result.OK, "teleport to home accepted");
        check(Math.abs(p.getX() - 40.5) < 0.01 && Math.abs(p.getZ() - 40.5) < 0.01 && Math.abs(p.getY() - gy) < 0.01, "player stands at home (" + p.getX() + "," + p.getY() + "," + p.getZ() + " gy=" + gy + ")");
        check(mirror().getDamageValue() == 1, "one durability point used");
        check(MirrorService.cooldowns().last(p.getUUID()) >= 0, "cooldown started");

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
        giveMirror(ModItems.DURABILITY - 2);
        check(go("home") == Gate.Result.OK && mirror().isBroken() == false && mirror().nextDamageWillBreak(), "last durability point used: mirror is now broken");
        MirrorService.cooldowns().clear(p.getUUID());
        check(go("farm") == Gate.Result.BROKEN, "broken mirror refused");
        check(mirror().is(ModItems.MAGIC_MIRROR), "broken mirror is not destroyed");
        check(mirror().isValidRepairItem(new ItemStack(Items.ENDER_PEARL)) && !mirror().isValidRepairItem(new ItemStack(Items.DIAMOND)),
                "anvil repair accepts the ingredient from the tag only");
        mirror().setDamageValue(0);
        check(go("farm") == Gate.Result.OK, "repaired mirror works again");

        // 7. not enough durability for a cross-dimension trip, and it refuses before charging
        reset();
        giveMirror(ModItems.DURABILITY - 1 - 2);
        check(go("nether") == Gate.Result.NO_COST && mirror().getDamageValue() == ModItems.DURABILITY - 3, "cross-dimension costs extra: not enough, nothing charged");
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
        check(open.costMode().equals("durability") && open.cost() == 1 && open.usesLeft() == ModItems.DURABILITY - 1, "list carries cost and uses left");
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
    }
}
