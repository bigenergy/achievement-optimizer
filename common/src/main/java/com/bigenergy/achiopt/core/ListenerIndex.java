package com.bigenergy.achiopt.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Index of one player's criterion listeners for one trigger, keyed by the only thing an event can match
 * (an item for {@code inventory_changed}, a recipe id for {@code recipe_unlocked}).
 * <p>
 * Vanilla tests every listener of the player on every event. With the index an event only visits:
 * <ul>
 *     <li>listeners that cannot be keyed (they are tested on every event, exactly like vanilla);</li>
 *     <li>listeners that asked for one unconditional check after they were registered;</li>
 *     <li>listeners stored under the event key.</li>
 * </ul>
 * Plain Java with no Minecraft types, so it can be unit-tested and benchmarked on its own.
 * Kept compact (no set per listener or per key) because there is one index per player.
 * Not thread-safe: criterion triggers only run on the server thread.
 *
 * @param <L> listener type (equals/hashCode like vanilla's listener set)
 * @param <K> key type (consistent equals/hashCode)
 */
public final class ListenerIndex<L, K> {

    /** Where a listener is stored. Built by the trigger-specific classifier. */
    public static final class Keys<K> {
        private static final Keys<Object> GENERIC = new Keys<>(null, false);

        final Object[] keys;
        final boolean checkOnceUnkeyed;

        private Keys(Object[] keys, boolean checkOnceUnkeyed) {
            this.keys = keys;
            this.checkOnceUnkeyed = checkOnceUnkeyed;
        }

        /** The listener may match any event: test it every time (vanilla behaviour). */
        @SuppressWarnings("unchecked")
        public static <K> Keys<K> generic() {
            return (Keys<K>) GENERIC;
        }

        /** The listener can only match events whose key is in {@code keys}. Duplicate keys must not be passed. */
        public static <K> Keys<K> of(Collection<K> keys) {
            return new Keys<>(keys.toArray(), false);
        }

        /**
         * Like {@link #of(Collection)}, but the listener is also tested once on the next event whatever its key.
         * Used for criteria that look at the whole inventory: the first check sees the inventory as it already is,
         * later checks only need to happen when one of the wanted items changes.
         */
        public static <K> Keys<K> ofCheckOnce(Collection<K> keys) {
            return new Keys<>(keys.toArray(), true);
        }

        public boolean isGeneric() {
            return keys == null;
        }
    }

    /** Bucket holding more than one listener; a single listener is stored directly. */
    private static final class Many extends ArrayList<Object> {
        Many(Object first, Object second) {
            super(4);
            add(first);
            add(second);
        }
    }

    private final Function<L, Keys<K>> classifier;
    private final Map<L, Keys<K>> entries = new HashMap<>();
    private final Map<Object, Object> buckets = new HashMap<>();
    private final Set<L> generic = new LinkedHashSet<>();
    private final Set<L> checkOnce = new LinkedHashSet<>();

    public ListenerIndex(Function<L, Keys<K>> classifier) {
        this.classifier = classifier;
    }

    public void add(L listener) {
        if (entries.containsKey(listener)) {
            return;
        }
        Keys<K> keys;
        try {
            keys = classifier.apply(listener);
        } catch (RuntimeException e) {
            // Unbound tag, broken modded predicate... Keep vanilla behaviour for this listener.
            keys = null;
        }
        if (keys == null) {
            keys = Keys.generic();
        }
        entries.put(listener, keys);
        if (keys.keys == null) {
            generic.add(listener);
            return;
        }
        for (Object key : keys.keys) {
            Object bucket = buckets.get(key);
            if (bucket == null) {
                buckets.put(key, listener);
            } else if (bucket instanceof Many many) {
                many.add(listener);
            } else {
                buckets.put(key, new Many(bucket, listener));
            }
        }
        if (keys.checkOnceUnkeyed) {
            checkOnce.add(listener);
        }
    }

    public void remove(L listener) {
        Keys<K> keys = entries.remove(listener);
        if (keys == null) {
            return;
        }
        if (keys.keys == null) {
            generic.remove(listener);
            return;
        }
        for (Object key : keys.keys) {
            Object bucket = buckets.get(key);
            if (bucket instanceof Many many) {
                many.remove(listener);
                if (many.size() == 1) {
                    buckets.put(key, many.get(0));
                }
            } else if (bucket != null && bucket.equals(listener)) {
                buckets.remove(key);
            }
        }
        checkOnce.remove(listener);
    }

    /**
     * Calls {@code visitor} once for every listener that may match an event with the given key.
     * The visitor must not add or remove listeners; collect matches and run them afterwards (as vanilla does).
     *
     * @return number of visited listeners
     */
    @SuppressWarnings("unchecked")
    public int forEachCandidate(K key, Consumer<L> visitor) {
        int visited = 0;
        for (L listener : generic) {
            visitor.accept(listener);
            visited++;
        }
        boolean recheck = !checkOnce.isEmpty();
        if (recheck) {
            for (L listener : checkOnce) {
                visitor.accept(listener);
                visited++;
            }
        }
        Object bucket = key == null ? null : buckets.get(key);
        if (bucket instanceof Many many) {
            for (int i = 0, size = many.size(); i < size; i++) {
                L listener = (L) many.get(i);
                if (!recheck || !checkOnce.contains(listener)) {
                    visitor.accept(listener);
                    visited++;
                }
            }
        } else if (bucket != null) {
            L listener = (L) bucket;
            if (!recheck || !checkOnce.contains(listener)) {
                visitor.accept(listener);
                visited++;
            }
        }
        if (recheck) {
            checkOnce.clear();
        }
        return visited;
    }

    /** Number of indexed listeners. Compared with vanilla's listener set to detect missed updates. */
    public int size() {
        return entries.size();
    }

    public int genericCount() {
        return generic.size();
    }

    public int keyCount() {
        return buckets.size();
    }
}
