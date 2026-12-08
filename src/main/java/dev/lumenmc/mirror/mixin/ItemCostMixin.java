package dev.lumenmc.mirror.mixin;

import dev.lumenmc.mirror.MirrorItems;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cartographers buy compasses and take one for explorer maps, and a plain cost accepts any components: the mirror (or the marker) would
 * be traded away. A cost that does not ask for components never takes our items; a custom trade that does ask for them still works.
 */
@Mixin(ItemCost.class)
public abstract class ItemCostMixin {
    @Shadow
    @Final
    private DataComponentExactPredicate components;

    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void lumenmirror$keepOurs(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (components.isEmpty() && (MirrorItems.isMirror(stack) || MirrorItems.isMarker(stack))) cir.setReturnValue(false);
    }
}
