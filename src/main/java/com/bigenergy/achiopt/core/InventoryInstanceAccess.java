package com.bigenergy.achiopt.core;

import net.minecraft.advancements.critereon.ItemPredicate;

/** Implemented by {@code InventoryChangeTrigger.TriggerInstance} through a mixin (its fields are private in 1.20.1). */
public interface InventoryInstanceAccess {

    /** True when the occupied/full/empty slot bounds accept any count. */
    boolean achiopt$slotsAny();

    ItemPredicate[] achiopt$predicates();
}
