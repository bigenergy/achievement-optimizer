package com.bigenergy.achiopt.core;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Indexed replacements for {@code InventoryChangeTrigger.trigger} and {@code RecipeUnlockedTrigger.trigger}.
 * Same checks as vanilla, run on fewer listeners: listeners that cannot match the event are never visited.
 */
public final class CriteriaDispatcher {

    private CriteriaDispatcher() {
    }

    // ------------------------------------------------------------------ inventory_changed

    private static final Function<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>, ListenerIndex.Keys<Object>>
            INVENTORY_KEYS = listener -> inventoryKeys(listener.trigger());

    public static void inventoryChanged(IndexedTrigger trigger, ServerPlayer player, Inventory inventory, ItemStack stack) {
        AchiOptStats.inventoryEvents++;
        PlayerAdvancements advancements = player.getAdvancements();
        Set<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> listeners = listeners(trigger, advancements);
        if (listeners == null || listeners.isEmpty()) {
            AchiOptStats.slotScansSkipped++;
            return;
        }
        AchiOptStats.inventoryVanillaChecks += listeners.size();

        ListenerIndex<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>, Object> index =
                index(trigger, advancements, listeners, INVENTORY_KEYS);
        InventoryVisitor visitor = new InventoryVisitor(player, inventory, stack);
        AchiOptStats.inventoryChecks += index.forEachCandidate(stack.getItem(), visitor);
        if (!visitor.counted) {
            AchiOptStats.slotScansSkipped++;
        }
        visitor.run(advancements);
    }

    /**
     * Vanilla {@code TriggerInstance.matches}:
     * no item predicates: any change matches (only slot counts matter) - generic;
     * one predicate: the changed stack must match it - keyed by the predicate's items;
     * several predicates: the whole inventory must contain all of them, whatever changed - keyed by every wanted item
     * plus one unconditional check, unless slot counts or player conditions can change the result on their own.
     */
    static ListenerIndex.Keys<Object> inventoryKeys(InventoryChangeTrigger.TriggerInstance instance) {
        List<ItemPredicate> predicates = instance.items();
        if (predicates.isEmpty()) {
            return ListenerIndex.Keys.generic();
        }
        if (predicates.size() == 1) {
            Set<Object> items = itemsOf(predicates.get(0));
            return items == null ? ListenerIndex.Keys.generic() : ListenerIndex.Keys.of(items);
        }
        if (!slotsAny(instance.slots()) || instance.player().isPresent()) {
            return ListenerIndex.Keys.generic();
        }
        Set<Object> all = new HashSet<>();
        for (ItemPredicate predicate : predicates) {
            Set<Object> items = itemsOf(predicate);
            if (items == null) {
                return ListenerIndex.Keys.generic();
            }
            all.addAll(items);
        }
        return ListenerIndex.Keys.ofCheckOnce(all);
    }

    /** Items a predicate can match, or {@code null} if it has no item restriction. */
    private static Set<Object> itemsOf(ItemPredicate predicate) {
        Optional<HolderSet<Item>> items = predicate.items();
        if (items.isEmpty()) {
            return null;
        }
        Set<Object> out = new HashSet<>();
        for (Holder<Item> holder : items.get()) {
            out.add(holder.value());
        }
        return out;
    }

    private static boolean slotsAny(InventoryChangeTrigger.TriggerInstance.Slots slots) {
        return slots.occupied().isAny() && slots.full().isAny() && slots.empty().isAny();
    }

    private static final class InventoryVisitor extends Visitor<InventoryChangeTrigger.TriggerInstance> {
        private final Inventory inventory;
        private final ItemStack stack;
        boolean counted;
        private int full;
        private int empty;
        private int occupied;

        InventoryVisitor(ServerPlayer player, Inventory inventory, ItemStack stack) {
            super(player);
            this.inventory = inventory;
            this.stack = stack;
        }

        @Override
        boolean matches(InventoryChangeTrigger.TriggerInstance instance) {
            if (!counted && !slotsAny(instance.slots())) {
                countSlots();
            }
            // With "any" slot bounds the counts are not read, so zeros are fine.
            return instance.matches(inventory, stack, full, empty, occupied);
        }

        /** Same counting as vanilla {@code InventoryChangeTrigger.trigger}. */
        private void countSlots() {
            counted = true;
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack slot = inventory.getItem(i);
                if (slot.isEmpty()) {
                    empty++;
                } else {
                    occupied++;
                    if (slot.getCount() >= slot.getMaxStackSize()) {
                        full++;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ recipe_unlocked

    private static final Function<CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>, ListenerIndex.Keys<Object>>
            RECIPE_KEYS = listener -> ListenerIndex.Keys.of(List.of(listener.trigger().recipe()));

    public static void recipeUnlocked(IndexedTrigger trigger, ServerPlayer player, RecipeHolder<?> recipe) {
        AchiOptStats.recipeEvents++;
        PlayerAdvancements advancements = player.getAdvancements();
        Set<CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>> listeners = listeners(trigger, advancements);
        if (listeners == null || listeners.isEmpty()) {
            return;
        }
        AchiOptStats.recipeVanillaChecks += listeners.size();

        ListenerIndex<CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>, Object> index =
                index(trigger, advancements, listeners, RECIPE_KEYS);
        Visitor<RecipeUnlockedTrigger.TriggerInstance> visitor = new Visitor<>(player) {
            @Override
            boolean matches(RecipeUnlockedTrigger.TriggerInstance instance) {
                return instance.matches(recipe);
            }
        };
        AchiOptStats.recipeChecks += index.forEachCandidate(recipe.id(), visitor);
        visitor.run(advancements);
    }

    // ------------------------------------------------------------------ shared

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.advancements.CriterionTriggerInstance> Set<CriterionTrigger.Listener<T>> listeners(IndexedTrigger trigger, PlayerAdvancements advancements) {
        return (Set<CriterionTrigger.Listener<T>>) trigger.achiopt$listeners(advancements);
    }

    @SuppressWarnings("unchecked")
    private static <L, K> ListenerIndex<L, K> index(IndexedTrigger trigger, PlayerAdvancements advancements,
                                                    Set<L> listeners, Function<L, ListenerIndex.Keys<K>> classifier) {
        ListenerIndex<L, K> index = (ListenerIndex<L, K>) trigger.achiopt$index(advancements);
        // Built lazily on the first event (not during login), rebuilt if it ever disagrees with vanilla's set.
        if (index == null || index.size() != listeners.size()) {
            index = new ListenerIndex<>(classifier);
            for (L listener : listeners) {
                index.add(listener);
            }
            trigger.achiopt$putIndex(advancements, index);
            AchiOptStats.indexBuilds++;
        }
        return index;
    }

    /** Collects matching listeners, then runs them, like {@code SimpleCriterionTrigger.trigger}. */
    private abstract static class Visitor<T extends net.minecraft.advancements.critereon.SimpleCriterionTrigger.SimpleInstance>
            implements Consumer<CriterionTrigger.Listener<T>> {
        private final ServerPlayer player;
        private LootContext context;
        private List<CriterionTrigger.Listener<T>> matched;

        Visitor(ServerPlayer player) {
            this.player = player;
        }

        abstract boolean matches(T instance);

        @Override
        public final void accept(CriterionTrigger.Listener<T> listener) {
            T instance = listener.trigger();
            if (!matches(instance)) {
                return;
            }
            Optional<ContextAwarePredicate> playerPredicate = instance.player();
            if (playerPredicate.isPresent()) {
                if (context == null) {
                    context = EntityPredicate.createContext(player, player);
                }
                if (!playerPredicate.get().matches(context)) {
                    return;
                }
            }
            if (matched == null) {
                matched = new ArrayList<>();
            }
            matched.add(listener);
        }

        final void run(PlayerAdvancements advancements) {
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
}
