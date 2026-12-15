package com.bigenergy.achiopt.mixin;

import com.bigenergy.achiopt.config.AchiOptConfig;
import com.bigenergy.achiopt.core.CriteriaDispatcher;
import com.bigenergy.achiopt.core.IndexedTrigger;
import net.minecraft.advancements.criterion.RecipeUnlockedTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * One recipe unlock used to test every recipe advancement of the player (thousands in modpacks), so unlocking
 * N recipes cost N x thousands checks. With the index it only tests the advancements waiting for that recipe.
 */
@Mixin(RecipeUnlockedTrigger.class)
public abstract class RecipeUnlockedTriggerMixin {

    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/crafting/RecipeHolder;)V",
            at = @At("HEAD"), cancellable = true)
    private void achiopt$indexedTrigger(ServerPlayer player, RecipeHolder<?> recipe, CallbackInfo ci) {
        if (!AchiOptConfig.indexRecipes()) {
            return;
        }
        ci.cancel();
        CriteriaDispatcher.recipeUnlocked((IndexedTrigger) (Object) this, player, recipe);
    }
}
