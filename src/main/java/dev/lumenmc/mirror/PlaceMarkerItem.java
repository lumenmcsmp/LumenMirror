package dev.lumenmc.mirror;

import dev.lumenmc.mirror.save.MarkerService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;

import java.util.function.Consumer;

/**
 * The Place Marker. Placing it puts a vanilla lodestone and saves a place; see {@link MarkerService}. Operators only: the server checks.
 * Not a BlockItem on purpose, so no custom block is registered.
 */
public class PlaceMarkerItem extends Item {
    public PlaceMarkerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide() || !(ctx.getPlayer() instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        MarkerService.Begin b = MarkerService.begin(sp, ctx.getClickedPos(), ctx.getClickedFace(), true);
        if (!b.ok()) sp.sendSystemMessage(Component.literal(b.error()), true);
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("lumenmirror.tooltip.marker").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
