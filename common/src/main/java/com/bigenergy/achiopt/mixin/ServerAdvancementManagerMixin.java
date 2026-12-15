package com.bigenergy.achiopt.mixin;

import com.bigenergy.achiopt.core.AdvancementFilter;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.Identifier;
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
    private Map<Identifier, Advancement> achiopt$filter(Map<Identifier, Advancement> advancements) {
        return AdvancementFilter.filter(advancements);
    }
}
