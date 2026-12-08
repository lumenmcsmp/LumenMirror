package dev.lumenmc.mirror.mixin;

import dev.lumenmc.mirror.MirrorItems;
import java.util.Optional;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The mirror is a compass and the marker an echo shard, so vanilla recipes (map, recovery compass, grid repair) would consume them. No
 * recipe matches while one of them is in the input: crafting table, 2x2 grid and crafter all look recipes up here. The mirror's own
 * recipe uses plain items and the anvil does not use recipes, so neither is affected.
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void lumenmirror$guard(RecipeType<T> type, I input, Level level,
            CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        if (lumenmirror$hasOurs(input)) cir.setReturnValue(Optional.empty());
    }

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void lumenmirror$guardHinted(RecipeType<T> type, I input, Level level,
            RecipeHolder<T> hint, CallbackInfoReturnable<Optional<RecipeHolder<T>>> cir) {
        if (lumenmirror$hasOurs(input)) cir.setReturnValue(Optional.empty());
    }

    private static boolean lumenmirror$hasOurs(RecipeInput input) {
        for (int i = 0; i < input.size(); i++) {
            if (MirrorItems.isMirror(input.getItem(i)) || MirrorItems.isMarker(input.getItem(i))) return true;
        }
        return false;
    }
}
