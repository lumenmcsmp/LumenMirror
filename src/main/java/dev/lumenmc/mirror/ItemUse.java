package dev.lumenmc.mirror;

import dev.lumenmc.mirror.save.MarkerService;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * What using our items does. The items are vanilla (compass, echo shard), so the behaviour hangs on Fabric's use events instead of an
 * Item subclass. Everything real happens on the server; a client that has the mod only returns SUCCESS to swing the arm.
 */
public final class ItemUse {
    private ItemUse() {}

    public static void register() {
        UseItemCallback.EVENT.register(ItemUse::useItem);
        UseBlockCallback.EVENT.register(ItemUse::useBlock);
    }

    /** Right click in the air. */
    public static InteractionResult useItem(Player player, Level level, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || !MirrorItems.isMirror(stack)) return InteractionResult.PASS;
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        MirrorService.open(sp);
        return InteractionResult.SUCCESS_SERVER;
    }

    /**
     * Right click on a block. The mirror only reacts on a lodestone, where the vanilla compass would link itself to it: that is cancelled
     * and the mirror opens instead (anywhere else the click falls through to the block and then to {@link #useItem}). The marker places
     * itself on the clicked block, except when the block has a menu (chest, table, furnace...) and the player is not sneaking, so the
     * marker does not stop you from opening things.
     */
    public static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator()) return InteractionResult.PASS;
        boolean mirror = MirrorItems.isMirror(stack);
        boolean marker = !mirror && MirrorItems.isMarker(stack);
        if (!mirror && !marker) return InteractionResult.PASS;
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (mirror) {
            if (!state.is(Blocks.LODESTONE)) return InteractionResult.PASS;
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            MirrorService.open(sp);
            return InteractionResult.SUCCESS_SERVER;
        }
        if (!player.isSecondaryUseActive() && state.getMenuProvider(level, hit.getBlockPos()) != null) return InteractionResult.PASS;
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        MarkerService.Begin b = MarkerService.begin(sp, hit.getBlockPos(), hit.getDirection(), true);
        if (!b.ok()) sp.sendSystemMessage(Component.literal(b.error()), true);
        return InteractionResult.SUCCESS_SERVER;
    }
}
