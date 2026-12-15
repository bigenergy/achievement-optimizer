package com.bigenergy.achiopt.mixins;

import com.bigenergy.achiopt.config.AchiOptConfig;
import com.bigenergy.achiopt.core.AchiOptStats;
import com.bigenergy.achiopt.core.IndexedTrigger;
import com.bigenergy.achiopt.core.ListenerIndex;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import com.bigenergy.achiopt.core.CriteriaDispatcher;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Keeps our per-player listener indexes in sync with vanilla's listener sets,
 * and builds the player loot context only when a criterion needs it.
 */
@Mixin(SimpleCriterionTrigger.class)
public abstract class SimpleCriterionTriggerMixin<T extends AbstractCriterionTriggerInstance> implements IndexedTrigger {

    @Shadow
    @Final
    private Map<PlayerAdvancements, Set<CriterionTrigger.Listener<T>>> players;

    @Unique
    private Map<PlayerAdvancements, ListenerIndex<CriterionTrigger.Listener<T>, ?>> achiopt$indexes;

    @Override
    public Set<?> achiopt$listeners(PlayerAdvancements advancements) {
        return this.players.get(advancements);
    }

    @Override
    public ListenerIndex<?, ?> achiopt$index(PlayerAdvancements advancements) {
        return this.achiopt$indexes == null ? null : this.achiopt$indexes.get(advancements);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void achiopt$putIndex(PlayerAdvancements advancements, ListenerIndex<?, ?> index) {
        if (this.achiopt$indexes == null) {
            this.achiopt$indexes = new HashMap<>();
        }
        this.achiopt$indexes.put(advancements, (ListenerIndex<CriterionTrigger.Listener<T>, ?>) index);
    }

    @Inject(method = "addPlayerListener", at = @At("RETURN"))
    private void achiopt$onAdd(PlayerAdvancements advancements, CriterionTrigger.Listener<T> listener, CallbackInfo ci) {
        if (this.achiopt$indexes != null) {
            ListenerIndex<CriterionTrigger.Listener<T>, ?> index = this.achiopt$indexes.get(advancements);
            if (index != null) {
                index.add(listener);
            }
        }
    }

    @Inject(method = "removePlayerListener", at = @At("RETURN"))
    private void achiopt$onRemove(PlayerAdvancements advancements, CriterionTrigger.Listener<T> listener, CallbackInfo ci) {
        if (this.achiopt$indexes != null) {
            ListenerIndex<CriterionTrigger.Listener<T>, ?> index = this.achiopt$indexes.get(advancements);
            if (index != null) {
                index.remove(listener);
            }
        }
    }

    @Inject(method = "removePlayerListeners", at = @At("RETURN"))
    private void achiopt$onRemoveAll(PlayerAdvancements advancements, CallbackInfo ci) {
        if (this.achiopt$indexes != null) {
            this.achiopt$indexes.remove(advancements);
        }
    }

    /**
     * Vanilla builds a loot context on every call, before knowing whether any criterion passes or has player
     * conditions. Same loop, the context is only built when a player predicate has to be tested.
     */
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Predicate;)V",
            at = @At("HEAD"), cancellable = true)
    private void achiopt$lazyContext(ServerPlayer player, Predicate<T> predicate, CallbackInfo ci) {
        if (!AchiOptConfig.lazyContext()) {
            return;
        }
        ci.cancel();
        PlayerAdvancements advancements = player.getAdvancements();
        Set<CriterionTrigger.Listener<T>> listeners = this.players.get(advancements);
        if (listeners == null || listeners.isEmpty()) {
            return;
        }
        LootContext context = null;
        List<CriterionTrigger.Listener<T>> matched = null;
        for (CriterionTrigger.Listener<T> listener : listeners) {
            T instance = listener.getTriggerInstance();
            if (!predicate.test(instance)) {
                continue;
            }
            ContextAwarePredicate playerPredicate = CriteriaDispatcher.playerPredicate(instance);
            if (playerPredicate != ContextAwarePredicate.ANY) {
                if (context == null) {
                    context = EntityPredicate.createContext(player, player);
                }
                if (!playerPredicate.matches(context)) {
                    continue;
                }
            }
            if (matched == null) {
                matched = new ArrayList<>();
            }
            matched.add(listener);
        }
        if (context == null) {
            AchiOptStats.lootContextsSkipped++;
        }
        if (matched != null) {
            for (CriterionTrigger.Listener<T> listener : matched) {
                listener.run(advancements);
            }
        }
    }
}
