package dev.lumenmc.mirror.mixin;

import dev.lumenmc.mirror.MirrorItems;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Magic Mirror is a compass, which no enchantment supports. For the mirror alone, Unbreaking and Mending count as supported (anvil,
 * books and the enchanting table); a plain compass is untouched. Nothing else changes: every other enchantment still refuses it.
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {
    @Inject(method = "isSupportedItem", at = @At("HEAD"), cancellable = true)
    private void lumenmirror$supported(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (MirrorItems.isMirror(stack) && lumenmirror$isDurabilityEnchant()) cir.setReturnValue(true);
    }

    @Inject(method = "isPrimaryItem", at = @At("HEAD"), cancellable = true)
    private void lumenmirror$primary(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (MirrorItems.isMirror(stack) && lumenmirror$isDurabilityEnchant()) cir.setReturnValue(true);
    }

    private boolean lumenmirror$isDurabilityEnchant() {
        Component d = ((Enchantment) (Object) this).description();
        return d.getContents() instanceof TranslatableContents t
                && (t.getKey().equals("enchantment.minecraft.unbreaking") || t.getKey().equals("enchantment.minecraft.mending"));
    }
}
