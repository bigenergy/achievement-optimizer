package com.bigenergy.achiopt.mixins;

import com.bigenergy.achiopt.config.AchiOptConfig;
import com.bigenergy.achiopt.core.CriteriaDispatcher;
import com.bigenergy.achiopt.core.IndexedTrigger;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes inventory changes through the item index instead of testing every criterion of the player.
 * Every event is still handled: nothing is skipped, throttled or delayed.
 */
@Mixin(InventoryChangeTrigger.class)
public abstract class InventoryChangeTriggerMixin {

    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private void achiopt$indexedTrigger(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo ci) {
        if (!AchiOptConfig.indexInventory()) {
            return;
        }
        ci.cancel();
        CriteriaDispatcher.inventoryChanged((IndexedTrigger) (Object) this, player, inventory, stack);
    }
}
