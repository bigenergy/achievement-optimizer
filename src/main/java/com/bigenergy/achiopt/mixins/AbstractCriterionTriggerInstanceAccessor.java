package com.bigenergy.achiopt.mixins;

import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractCriterionTriggerInstance.class)
public interface AbstractCriterionTriggerInstanceAccessor {

    @Invoker("getPlayerPredicate")
    ContextAwarePredicate achiopt$getPlayerPredicate();
}
