package com.bigenergy.achiopt.mixins;

import com.bigenergy.achiopt.core.AdvancementFilter;
import net.minecraft.resources.ResourceLocation;
import com.google.gson.JsonElement;
import net.minecraft.server.ServerAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Map;

/** Opt-in removal of recipe advancements and configured advancements before the tree is built. */
@Mixin(ServerAdvancementManager.class)
public abstract class ServerAdvancementManagerMixin {

    @ModifyVariable(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"), argsOnly = true)
    private Map<ResourceLocation, JsonElement> achiopt$filter(Map<ResourceLocation, JsonElement> advancements) {
        return AdvancementFilter.filter(advancements);
    }
}
