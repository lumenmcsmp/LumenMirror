package dev.lumenmc.mirror;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /lumenmirror go <id>}: the chat fallback for players without the mod. The clickable list the mirror prints runs it. It goes
 * through exactly the same server checks as the screen (mirror in hand, place marked for the mirror, cooldown, cost, safe landing...).
 * It is not advertised anywhere. {@code /lumenmirror give mirror|marker [player]} is for operators.
 */
public final class MirrorCommand {
    private MirrorCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lumenmirror")
                .then(Commands.literal("go")
                        .then(Commands.argument("id", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    MirrorService.handleCommand(p, StringArgumentType.getString(ctx, "id").trim());
                                    return 1;
                                })))
                .then(Commands.literal("give")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("mirror")
                                .executes(ctx -> give(ctx.getSource().getPlayerOrException(), MirrorItems.createMirror()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> give(EntityArgument.getPlayer(ctx, "player"), MirrorItems.createMirror()))))
                        .then(Commands.literal("marker")
                                .executes(ctx -> give(ctx.getSource().getPlayerOrException(), MirrorItems.createMarker(1)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> give(EntityArgument.getPlayer(ctx, "player"), MirrorItems.createMarker(1)))))));
    }

    private static int give(ServerPlayer p, ItemStack stack) {
        p.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
        return 1;
    }
}
