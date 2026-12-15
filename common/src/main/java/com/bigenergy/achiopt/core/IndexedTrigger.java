package com.bigenergy.achiopt.core;

import net.minecraft.server.PlayerAdvancements;

import java.util.Set;

/**
 * Implemented by {@code SimpleCriterionTrigger} through a mixin.
 * Gives access to vanilla's per-player listener sets and stores our per-player indexes next to them.
 */
public interface IndexedTrigger {

    /** Vanilla listener set of the player, or {@code null}. Do not modify. */
    Set<?> achiopt$listeners(PlayerAdvancements advancements);

    ListenerIndex<?, ?> achiopt$index(PlayerAdvancements advancements);

    void achiopt$putIndex(PlayerAdvancements advancements, ListenerIndex<?, ?> index);
}
