package dev.lumenmc.mirror;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /lumen mirror go <id>}: the chat fallback for players without the mod. The clickable list the mirror prints runs it. It goes
 * through exactly the same server checks as the screen (mirror in hand, place marked for the mirror, cooldown, cost, safe landing...).
 * It is not advertised anywhere. For operators: {@code /lumen mirror give mirror|marker [player]}, {@code /lumen mirror reload} (re-reads
 * the config) and {@code /lumen mirror panel [on|off]} (shows or changes the panel connection).
 */
public final class MirrorCommand {
    private MirrorCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lumen").then(Commands.literal("mirror")
                .then(Commands.literal("go")
                        .then(Commands.argument("id", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    MirrorService.handleCommand(p, StringArgumentType.getString(ctx, "id").trim());
                                    return 1;
                                })))
                .then(Commands.literal("reload")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> report(ctx.getSource(), Config.reload(Config.path()), "lumenmirror.command.reloaded")))
                .then(Commands.literal("panel")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> report(ctx.getSource(), true, state()))
                        .then(Commands.literal("on")
                                .executes(ctx -> report(ctx.getSource(), Config.setPanelConnection(Config.path(), true), "lumenmirror.command.panel_on")))
                        .then(Commands.literal("off")
                                .executes(ctx -> report(ctx.getSource(), Config.setPanelConnection(Config.path(), false), "lumenmirror.command.panel_off"))))
                .then(Commands.literal("give")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("mirror")
                                .executes(ctx -> give(ctx.getSource().getPlayerOrException(), MirrorItems.createMirror()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> give(EntityArgument.getPlayer(ctx, "player"), MirrorItems.createMirror()))))
                        .then(Commands.literal("marker")
                                .executes(ctx -> give(ctx.getSource().getPlayerOrException(), MirrorItems.createMarker(1)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> give(EntityArgument.getPlayer(ctx, "player"), MirrorItems.createMarker(1))))))));
    }

    private static String state() {
        return Config.INSTANCE.panelConnection ? "lumenmirror.command.panel_on" : "lumenmirror.command.panel_off";
    }

    private static int report(CommandSourceStack source, boolean ok, String key) {
        String lang = source.getPlayer() == null ? "en_us" : source.getPlayer().clientInformation().language();
        if (!ok) {
            source.sendFailure(Component.literal(Lang.tr(lang, "lumenmirror.command.bad_config")));
            return 0;
        }
        PlaceProviders.ensureLocalFile();
        source.sendSuccess(() -> Component.literal(Lang.tr(lang, key)), true);
        return 1;
    }

    private static int give(ServerPlayer p, ItemStack stack) {
        p.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
        return 1;
    }
}
