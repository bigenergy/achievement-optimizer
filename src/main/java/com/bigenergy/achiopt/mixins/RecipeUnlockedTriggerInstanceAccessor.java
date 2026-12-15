package com.bigenergy.achiopt.mixins;

import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RecipeUnlockedTrigger.TriggerInstance.class)
public interface RecipeUnlockedTriggerInstanceAccessor {

    @Accessor("recipe")
    ResourceLocation achiopt$getRecipe();
}
