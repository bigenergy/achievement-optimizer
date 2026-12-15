package com.bigenergy.achiopt.mixins;

import com.bigenergy.achiopt.core.InventoryInstanceAccess;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Same result as vanilla {@code matches}. With several item predicates vanilla copies them into a list and calls
 * removeIf per slot; this does one pass over the inventory with a boolean array and stops when all are found.
 */
@Mixin(InventoryChangeTrigger.TriggerInstance.class)
public abstract class InventoryChangeTriggerInstanceMixin implements InventoryInstanceAccess {

    @Shadow
    @Final
    private MinMaxBounds.Ints slotsOccupied;

    @Shadow
    @Final
    private MinMaxBounds.Ints slotsFull;

    @Shadow
    @Final
    private MinMaxBounds.Ints slotsEmpty;

    @Shadow
    @Final
    private ItemPredicate[] predicates;

    @Override
    public boolean achiopt$slotsAny() {
        return this.slotsOccupied.isAny() && this.slotsFull.isAny() && this.slotsEmpty.isAny();
    }

    @Override
    public ItemPredicate[] achiopt$predicates() {
        return this.predicates;
    }

    @Inject(method = "matches", at = @At("HEAD"), cancellable = true)
    private void achiopt$fastMatch(Inventory inventory, ItemStack changed, int full, int empty, int occupied,
                                   CallbackInfoReturnable<Boolean> cir) {
        if (!this.slotsFull.matches(full) || !this.slotsEmpty.matches(empty) || !this.slotsOccupied.matches(occupied)) {
            cir.setReturnValue(false);
            return;
        }

        ItemPredicate[] wanted = this.predicates;
        int size = wanted.length;
        if (size == 0) {
            cir.setReturnValue(true);
            return;
        }
        if (size == 1) {
            cir.setReturnValue(!changed.isEmpty() && wanted[0].matches(changed));
            return;
        }

        // One stack may satisfy several predicates, exactly like vanilla's removeIf.
        boolean[] found = new boolean[size];
        int remaining = size;
        int slots = inventory.getContainerSize();
        for (int i = 0; i < slots && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            for (int p = 0; p < size; p++) {
                if (!found[p] && wanted[p].matches(stack)) {
                    found[p] = true;
                    remaining--;
                }
            }
        }
        cir.setReturnValue(remaining == 0);
    }
}
