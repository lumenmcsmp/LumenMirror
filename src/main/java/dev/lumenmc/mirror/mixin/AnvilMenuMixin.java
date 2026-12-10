package dev.lumenmc.mirror.mixin;

import dev.lumenmc.mirror.MirrorItems;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The Magic Mirror is a vanilla compass with a durability component, and the anvil would repair it with ANY other compass (about 7
 * points each, much cheaper than the ender pearls the repair tag asks for). After the vanilla result is computed, a mirror on the left
 * only accepts a repair material (the tag) or another mirror (which conserves durability); anything else gives no result.
 * Server logic only; it changes nothing for other items.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin {
    @Shadow
    private DataSlot cost;

    @Inject(method = "createResult", at = @At("RETURN"))
    private void lumenmirror$onlyRealRepairs(CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        ItemStack left = menu.getSlot(0).getItem();
        ItemStack right = menu.getSlot(1).getItem();
        if (!MirrorItems.isMirror(left) || right.isEmpty() || MirrorItems.isMirror(right) || left.isValidRepairItem(right)
                || right.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) return; // books: Unbreaking / Mending
        if (menu.getSlot(2).getItem().isEmpty()) return;
        menu.getSlot(2).set(ItemStack.EMPTY);
        cost.set(0);
    }
}
