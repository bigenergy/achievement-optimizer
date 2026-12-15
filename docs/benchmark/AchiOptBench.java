import com.bigenergy.achiopt.core.ListenerIndex;

import java.util.*;
import java.util.function.Consumer;

/**
 * Simulation benchmark: vanilla InventoryChangeTrigger vs Cerulean 2.0.0 (default config) vs AchiOpt 3.0.
 *
 * - Vanilla: SimpleCriterionTrigger.trigger + InventoryChangeTrigger slot counting + TriggerInstance.matches
 *   (removeIf scan for multi-item criteria), modelled 1:1 from 26.1.2 bytecode.
 * - Cerulean: its InventoryChangeTriggerMixin (skip counter, emptied/decreased filters, global thresholds) and
 *   TriggerInstance quick-reject (count gate via previousStackSize, synchronized Config.get per check), from its source.
 * - AchiOpt: the real com.bigenergy.achiopt.core.ListenerIndex from the mod + the dispatcher logic of the mod.
 *
 * Every implementation replays exactly the same stream of inventory slot changes.
 */
public class AchiOptBench {

    // ------------------------------------------------------------------ game model

    static final class Item {
        final int id;
        final String name;
        Item(int id) { this.id = id; this.name = "mod" + (id % 40) + ":item_" + id; }
        @Override public String toString() { return name; }
    }

    static final Item AIR = new Item(0);

    /** Immutable snapshot of a slot, as passed to the trigger (vanilla passes a copy). */
    static final class Stack {
        final Item item;
        final int count;
        final int prev; // Cerulean's previousStackSize, set when the old stack in the slot was the same item
        Stack(Item item, int count, int prev) { this.item = item; this.count = count; this.prev = prev; }
        boolean isEmpty() { return item == AIR || count <= 0; }
        int max() { return 64; }
    }

    static final Stack EMPTY = new Stack(AIR, 0, 0);

    /** ItemPredicate: optional item set (direct list or tag), optional count bounds. */
    static final class Pred {
        final Set<Item> items; // null = any item
        final int min, max;    // -1 = unbounded
        Pred(Set<Item> items, int min, int max) { this.items = items; this.min = min; this.max = max; }
        boolean test(Stack s) {
            if (items != null && !items.contains(s.item)) return false;
            if (min >= 0 && s.count < min) return false;
            return max < 0 || s.count <= max;
        }
    }

    /** InventoryChangeTrigger.TriggerInstance (+ listener identity). */
    static final class Crit {
        final int id;
        final String kind;
        final Pred[] preds;
        final int occupiedMin; // -1 = any (only slot bound used by the generator)
        Crit(int id, String kind, Pred[] preds, int occupiedMin) {
            this.id = id; this.kind = kind; this.preds = preds; this.occupiedMin = occupiedMin;
        }
        boolean slotsAny() { return occupiedMin < 0; }
        boolean slotsMatch(int full, int empty, int occupied) { return occupiedMin < 0 || occupied >= occupiedMin; }

        /** Vanilla TriggerInstance.matches. */
        boolean vanillaMatches(Stack[] inv, Stack changed, int full, int empty, int occupied) {
            if (!slotsMatch(full, empty, occupied)) return false;
            if (preds.length == 0) return true;
            if (preds.length != 1) {
                List<Pred> list = new ArrayList<>(Arrays.asList(preds));
                for (Stack s : inv) {
                    if (list.isEmpty()) return true;
                    if (!s.isEmpty()) list.removeIf(p -> p.test(s));
                }
                return list.isEmpty();
            }
            return !changed.isEmpty() && preds[0].test(changed);
        }

        /** AchiOpt TriggerInstance mixin: one pass, boolean[]. */
        boolean fastMatches(Stack[] inv, Stack changed, int full, int empty, int occupied) {
            if (!slotsMatch(full, empty, occupied)) return false;
            int size = preds.length;
            if (size == 0) return true;
            if (size == 1) return !changed.isEmpty() && preds[0].test(changed);
            boolean[] found = new boolean[size];
            int remaining = size;
            for (int i = 0; i < inv.length && remaining > 0; i++) {
                Stack s = inv[i];
                if (s.isEmpty()) continue;
                for (int p = 0; p < size; p++) {
                    if (!found[p] && preds[p].test(s)) { found[p] = true; if (--remaining == 0) break; }
                }
            }
            return remaining == 0;
        }
    }

    // ------------------------------------------------------------------ implementations

    interface Impl {
        String name();
        void reset(List<Crit> crits);
        void trigger(Stack[] inv, Stack changed);
        BitSet awarded();
        long checks();
    }

    /** Player listener set as vanilla keeps it (HashSet), with award = remove listener. */
    abstract static class Base implements Impl {
        Set<Crit> listeners;
        BitSet awarded;
        long checks;
        public void reset(List<Crit> crits) { listeners = new HashSet<>(crits); awarded = new BitSet(); checks = 0; }
        void award(Crit c) { if (listeners.remove(c)) { awarded.set(c.id); onRemove(c); } }
        void onRemove(Crit c) { }
        public BitSet awarded() { return awarded; }
        public long checks() { return checks; }
        static int[] count(Stack[] inv) {
            int full = 0, empty = 0, occupied = 0;
            for (Stack s : inv) {
                if (s.isEmpty()) empty++;
                else { occupied++; if (s.count >= s.max()) full++; }
            }
            return new int[]{full, empty, occupied};
        }
    }

    static final class Vanilla extends Base {
        public String name() { return "Vanilla"; }
        public void trigger(Stack[] inv, Stack changed) {
            int[] c = count(inv);
            if (listeners.isEmpty()) return;
            List<Crit> matched = null;
            for (Crit crit : listeners) {
                checks++;
                if (crit.vanillaMatches(inv, changed, c[0], c[1], c[2])) {
                    if (matched == null) matched = new ArrayList<>();
                    matched.add(crit);
                }
            }
            if (matched != null) for (Crit crit : matched) award(crit);
        }
    }

    static final class Cerulean extends Base {
        /** toni.cerulean.util.Config: read through a static synchronized getter. */
        static final class Config {
            static final Config INSTANCE = new Config();
            boolean enableSkipTicks = true, ignoreEmptied = true, ignoreDecreased = true,
                    optimizeIncreased = true, checkCountFirst = true, optimizeMulti = true;
            static synchronized Config get() { return INSTANCE; }
        }
        final Map<String, Integer> skipMap = new HashMap<>();
        int[] thresholds;

        public String name() { return "Cerulean 2.0"; }

        @Override public void reset(List<Crit> crits) {
            super.reset(crits);
            skipMap.clear();
            SortedSet<Integer> t = new TreeSet<>();
            t.add(1);
            for (Crit c : crits) for (Pred p : c.preds) if (p.min > 1) t.add(p.min);
            thresholds = t.stream().mapToInt(Integer::intValue).toArray();
        }

        boolean passesThreshold(Stack s) {
            for (int thr : thresholds) if (s.prev < thr && s.count >= thr) return true;
            return false;
        }

        public void trigger(Stack[] inv, Stack changed) {
            Config config = Config.get();
            if (config.enableSkipTicks) {
                String itemName = changed.item.toString();
                int skip = skipMap.getOrDefault(itemName, 5);
                if (skip < 4) { skip++; skipMap.put(itemName, skip); return; }
                skipMap.put(itemName, 0);
            }
            if ((changed.isEmpty() && config.ignoreEmptied)
                    || (config.ignoreDecreased && changed.count < changed.prev)
                    || (config.optimizeIncreased && !passesThreshold(changed))) {
                return;
            }
            // vanilla InventoryChangeTrigger.trigger + SimpleCriterionTrigger.trigger
            int[] c = count(inv);
            if (listeners.isEmpty()) return;
            List<Crit> matched = null;
            for (Crit crit : listeners) {
                checks++;
                if (quickReject(crit, changed)) continue;
                if (crit.vanillaMatches(inv, changed, c[0], c[1], c[2])) {
                    if (matched == null) matched = new ArrayList<>();
                    matched.add(crit);
                }
            }
            if (matched != null) for (Crit crit : matched) award(crit);
        }

        /** InventoryChangeTriggerInstanceMixin.cerulean$quickReject. */
        boolean quickReject(Crit crit, Stack stack) {
            Config config = Config.get();
            if (crit.preds.length == 1) {
                return config.checkCountFirst && !stack.isEmpty() && !fasterMatches(crit.preds[0], stack);
            } else if (crit.preds.length > 1 && config.optimizeMulti) {
                for (Pred p : crit.preds) if (p.test(stack)) return false;
                return true;
            }
            return false;
        }

        /** ItemPredicateMixin.cerulean$fasterMatches. */
        static boolean fasterMatches(Pred p, Stack s) {
            Integer minThr = p.min >= 0 ? p.min : null;
            Integer maxThr = p.max >= 0 ? p.max : null;
            int count = s.count;
            int prev = s.prev;
            if ((minThr == null ? prev == 0 : (prev < minThr && minThr <= count)) && (maxThr == null || count <= maxThr)) {
                return p.test(s);
            }
            return false;
        }
    }

    static final class AchiOpt extends Base {
        ListenerIndex<Crit, Item> index;

        public String name() { return "AchiOpt 3.0"; }

        /** Same classification as CriteriaDispatcher.inventoryKeys. */
        static ListenerIndex.Keys<Item> keys(Crit c) {
            if (c.preds.length == 0) return ListenerIndex.Keys.generic();
            if (c.preds.length == 1) {
                return c.preds[0].items == null ? ListenerIndex.Keys.generic() : ListenerIndex.Keys.of(c.preds[0].items);
            }
            if (!c.slotsAny()) return ListenerIndex.Keys.generic();
            Set<Item> all = new HashSet<>();
            for (Pred p : c.preds) {
                if (p.items == null) return ListenerIndex.Keys.generic();
                all.addAll(p.items);
            }
            return ListenerIndex.Keys.ofCheckOnce(all);
        }

        @Override public void reset(List<Crit> crits) {
            super.reset(crits);
            index = null; // built lazily on the first event, like the mod
        }

        @Override void onRemove(Crit c) {
            if (index != null) index.remove(c); // SimpleCriterionTriggerMixin.removePlayerListener hook
        }

        public void trigger(Stack[] inv, Stack changed) {
            if (listeners.isEmpty()) return;
            if (index == null || index.size() != listeners.size()) {
                index = new ListenerIndex<>(AchiOpt::keys);
                for (Crit c : listeners) index.add(c);
            }
            Visitor v = new Visitor(inv, changed);
            checks += index.forEachCandidate(changed.item, v);
            if (v.matched != null) for (Crit crit : v.matched) award(crit);
        }

        static final class Visitor implements Consumer<Crit> {
            final Stack[] inv; final Stack changed;
            boolean counted; int full, empty, occupied;
            List<Crit> matched;
            Visitor(Stack[] inv, Stack changed) { this.inv = inv; this.changed = changed; }
            public void accept(Crit crit) {
                if (!counted && !crit.slotsAny()) {
                    counted = true;
                    int[] c = count(inv);
                    full = c[0]; empty = c[1]; occupied = c[2];
                }
                if (crit.fastMatches(inv, changed, full, empty, occupied)) {
                    if (matched == null) matched = new ArrayList<>();
                    matched.add(crit);
                }
            }
        }
    }

    // ------------------------------------------------------------------ workload

    static final class Scenario {
        final String name;
        final Item[] items;
        final List<Crit> crits = new ArrayList<>();
        final int[] slot;      // event slot
        final Stack[] stack;   // event stack (snapshot after the change)
        Scenario(String name, Item[] items, int events) {
            this.name = name; this.items = items; slot = new int[events]; stack = new Stack[events];
        }
    }

    /**
     * @param recipeCrits   recipe-unlock style criteria: one predicate, 1-3 items or a tag
     * @param countCrits    "obtain N of X" (N = 16/32/64)
     * @param multiCrits    "have X and Y (and Z)"
     * @param slotCrits     "N occupied slots"
     */
    static Scenario build(String name, long seed, int universe, int poolSize, int recipeCrits, int countCrits,
                          int multiCrits, int slotCrits, int events) {
        Random r = new Random(seed);
        Item[] items = new Item[universe + 1];
        items[0] = AIR;
        for (int i = 1; i <= universe; i++) items[i] = new Item(i);
        Scenario sc = new Scenario(name, items, events);
        // the items this player actually meets during the session, in discovery order
        List<Item> pool = new ArrayList<>(Arrays.asList(items).subList(1, items.length));
        Collections.shuffle(pool, r);
        pool = new ArrayList<>(pool.subList(0, poolSize));

        // tags: 3% of recipes use a tag of 5-40 items
        int id = 0;
        for (int i = 0; i < recipeCrits; i++) {
            double t = r.nextDouble();
            Set<Item> set = new HashSet<>();
            int n = t < 0.75 ? 1 : t < 0.97 ? 2 + r.nextInt(2) : 5 + r.nextInt(36);
            while (set.size() < n) set.add(items[1 + r.nextInt(universe)]);
            sc.crits.add(new Crit(id++, "recipe", new Pred[]{new Pred(set, -1, -1)}, -1));
        }
        int[] amounts = {16, 32, 64};
        for (int i = 0; i < countCrits; i++) {
            Item it = pool.get(r.nextInt(Math.min(60, pool.size()))); // items the player picks up often
            sc.crits.add(new Crit(id++, "count", new Pred[]{new Pred(Set.of(it), amounts[r.nextInt(3)], -1)}, -1));
        }
        for (int i = 0; i < multiCrits; i++) {
            int n = 2 + r.nextInt(3);
            Pred[] preds = new Pred[n];
            Set<Item> used = new HashSet<>();
            for (int p = 0; p < n; p++) {
                Item it;
                do { it = r.nextDouble() < 0.8 ? pool.get(r.nextInt(pool.size())) : items[1 + r.nextInt(universe)]; } while (!used.add(it));
                preds[p] = new Pred(Set.of(it), -1, -1);
            }
            sc.crits.add(new Crit(id++, "multi", preds, -1));
        }
        for (int i = 0; i < slotCrits; i++) {
            sc.crits.add(new Crit(id++, "slots", new Pred[0], 8 + r.nextInt(25)));
        }

        // player session: inventory of 36 slots, items discovered over time, common items reused
        Stack[] inv = new Stack[36];
        Arrays.fill(inv, EMPTY);
        List<Item> known = new ArrayList<>();
        Item lastPicked = null;
        int e = 0;
        while (e < events) {
            double a = r.nextDouble();
            if (a < 0.55) { // pick up 1-4 items
                Item it;
                if (lastPicked != null && r.nextDouble() < 0.6) {
                    it = lastPicked; // mining a vein, chopping a tree: the same item again
                } else if (known.isEmpty() || (known.size() < pool.size() && r.nextDouble() < 0.004)) {
                    it = pool.get(known.size());
                    known.add(it);
                } else {
                    // skewed towards a few common items
                    int k = (int) Math.floor(Math.pow(r.nextDouble(), 2.2) * known.size());
                    it = known.get(Math.min(k, known.size() - 1));
                }
                lastPicked = it;
                int amount = r.nextDouble() < 0.8 ? 1 : 2 + r.nextInt(3);
                int target = -1;
                for (int s = 0; s < inv.length; s++) if (inv[s].item == it && inv[s].count < 64) { target = s; break; }
                if (target < 0) for (int s = 0; s < inv.length; s++) if (inv[s].isEmpty()) { target = s; break; }
                if (target < 0) continue;
                Stack old = inv[target];
                int count = Math.min(64, old.count + amount);
                Stack now = new Stack(it, count, old.item == it ? old.count : 0);
                inv[target] = now;
                sc.slot[e] = target; sc.stack[e] = now; e++;
            } else if (a < 0.85) { // use / place one
                lastPicked = null;
                int s = r.nextInt(inv.length);
                if (inv[s].isEmpty()) continue;
                Stack old = inv[s];
                Stack now = old.count <= 1 ? EMPTY : new Stack(old.item, old.count - 1, old.count);
                inv[s] = now;
                sc.slot[e] = s; sc.stack[e] = now; e++;
            } else if (a < 0.95) { // move a stack to an empty slot
                int from = r.nextInt(inv.length);
                int to = r.nextInt(inv.length);
                if (inv[from].isEmpty() || !inv[to].isEmpty() || e + 2 > events) continue;
                Stack moved = new Stack(inv[from].item, inv[from].count, 0);
                inv[from] = EMPTY;
                sc.slot[e] = from; sc.stack[e] = EMPTY; e++;
                inv[to] = moved;
                sc.slot[e] = to; sc.stack[e] = moved; e++;
            } else { // drop a stack
                int s = r.nextInt(inv.length);
                if (inv[s].isEmpty()) continue;
                inv[s] = EMPTY;
                sc.slot[e] = s; sc.stack[e] = EMPTY; e++;
            }
        }
        return sc;
    }

    static long replay(Scenario sc, Impl impl) {
        impl.reset(sc.crits);
        Stack[] inv = new Stack[36];
        Arrays.fill(inv, EMPTY);
        long start = System.nanoTime();
        for (int e = 0; e < sc.slot.length; e++) {
            inv[sc.slot[e]] = sc.stack[e];
            impl.trigger(inv, sc.stack[e]);
        }
        return System.nanoTime() - start;
    }

    // ------------------------------------------------------------------ recipe_unlocked burst

    static final class RecipeCrit {
        final String recipe;
        RecipeCrit(String recipe) { this.recipe = recipe; }
        boolean matches(String unlocked) { return recipe.equals(unlocked); } // ResourceLocation.equals in 1.20/1.21
    }

    static long recipeBurst(int recipes, boolean indexed) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < recipes; i++) ids.add("mod" + (i % 60) + ":recipe/item_" + i);
        Set<RecipeCrit> listeners = new HashSet<>();
        for (String id : ids) listeners.add(new RecipeCrit(id));
        ListenerIndex<RecipeCrit, String> index = null;
        long start = System.nanoTime();
        for (String unlocked : ids) { // /recipe give @s *
            if (indexed) {
                if (index == null || index.size() != listeners.size()) {
                    index = new ListenerIndex<>(c -> ListenerIndex.Keys.of(List.of(c.recipe)));
                    for (RecipeCrit c : listeners) index.add(c);
                }
                List<RecipeCrit> matched = new ArrayList<>();
                index.forEachCandidate(unlocked, c -> { if (c.matches(unlocked)) matched.add(c); });
                for (RecipeCrit c : matched) { listeners.remove(c); index.remove(c); }
            } else {
                List<RecipeCrit> matched = null;
                for (RecipeCrit c : listeners) {
                    if (c.matches(unlocked)) { if (matched == null) matched = new ArrayList<>(); matched.add(c); }
                }
                if (matched != null) for (RecipeCrit c : matched) listeners.remove(c);
            }
        }
        if (!listeners.isEmpty()) throw new AssertionError("not all recipes unlocked");
        return System.nanoTime() - start;
    }

    // ------------------------------------------------------------------ main

    static long median(long[] v) { long[] c = v.clone(); Arrays.sort(c); return c[c.length / 2]; }

    static long usedAfterGc() {
        Runtime rt = Runtime.getRuntime();
        for (int i = 0; i < 4; i++) {
            System.gc();
            try { Thread.sleep(50); } catch (InterruptedException ignored) { }
        }
        return rt.totalMemory() - rt.freeMemory();
    }

    public static void main(String[] args) {
        Scenario[] scenarios = {
                // vanilla 26.1.2: ~1,480 recipe advancements + a few others using inventory_changed
                build("vanilla", 1, 1_300, 300, 1_480, 12, 10, 3, 200_000),
                // large modpack: tens of thousands of recipe advancements + quest-like criteria
                build("modpack", 2, 15_000, 450, 20_000, 300, 200, 20, 30_000),
        };
        StringBuilder csv = new StringBuilder("scenario,impl,criteria,ns_per_event,checks_per_event,awarded,awarded_recipe,awarded_count,awarded_multi,awarded_slots,vanilla_awarded,matches_vanilla\n");
        for (Scenario sc : scenarios) {
            Impl[] impls = {new Vanilla(), new Cerulean(), new AchiOpt()};
            // warm-up
            int events = sc.slot.length;
            int runs = sc.crits.size() > 5_000 ? 3 : 5;
            for (Impl impl : impls) replay(sc, impl);
            long[][] times = new long[impls.length][runs];
            for (int run = 0; run < runs; run++) {
                for (int i = 0; i < impls.length; i++) times[i][run] = replay(sc, impls[i]);
            }
            BitSet vanilla = null;
            for (int i = 0; i < impls.length; i++) {
                replay(sc, impls[i]);
                BitSet aw = impls[i].awarded();
                if (i == 0) vanilla = (BitSet) aw.clone();
                Map<String, Integer> byKind = new HashMap<>();
                for (Crit c : sc.crits) if (aw.get(c.id)) byKind.merge(c.kind, 1, Integer::sum);
                double ns = median(times[i]) / (double) events;
                double checks = impls[i].checks() / (double) events;
                boolean same = aw.equals(vanilla);
                System.out.printf(Locale.ROOT, "%-8s %-13s criteria=%,6d  %10.1f ns/event  %9.1f checks/event  awarded=%,d %s %s%n",
                        sc.name, impls[i].name(), sc.crits.size(), ns, checks, aw.cardinality(), byKind,
                        same ? "(same as vanilla)" : "(DIFFERS from vanilla: " + vanilla.cardinality() + ")");
                csv.append(String.format(Locale.ROOT, "%s,%s,%d,%.1f,%.2f,%d,%d,%d,%d,%d,%d,%s%n", sc.name, impls[i].name(),
                        sc.crits.size(), ns, checks, aw.cardinality(), byKind.getOrDefault("recipe", 0),
                        byKind.getOrDefault("count", 0), byKind.getOrDefault("multi", 0), byKind.getOrDefault("slots", 0),
                        vanilla.cardinality(), same));
            }
            // per-kind totals reachable in vanilla, for the report
            Map<String, Integer> total = new HashMap<>();
            for (Crit c : sc.crits) if (vanilla.get(c.id)) total.merge(c.kind, 1, Integer::sum);
            System.out.println("  vanilla awarded by kind: " + total);
        }

        // equivalence check on more seeds: AchiOpt must award exactly what vanilla awards
        for (long seed = 10; seed < 30; seed++) {
            Scenario sc = build("seed" + seed, seed, 2_000, 300, 2_000, 60, 60, 10, 40_000);
            Vanilla v = new Vanilla();
            AchiOpt a = new AchiOpt();
            replay(sc, v);
            replay(sc, a);
            if (!v.awarded().equals(a.awarded())) {
                throw new AssertionError("AchiOpt differs from vanilla on seed " + seed);
            }
        }
        System.out.println("equivalence: AchiOpt == vanilla on 20 extra seeds");

        // memory: one index per player
        {
            Scenario sc = build("memory", 2, 15_000, 450, 20_000, 300, 200, 20, 10);
            List<Object> keep = new ArrayList<>();
            long before = usedAfterGc();
            for (int i = 0; i < 30; i++) {
                ListenerIndex<Crit, Item> index = new ListenerIndex<>(AchiOpt::keys);
                for (Crit c : sc.crits) index.add(c);
                keep.add(index);
            }
            long after = usedAfterGc();
            double perIndex = (after - before) / 30.0;
            List<Object> sets = new ArrayList<>();
            before = usedAfterGc();
            for (int i = 0; i < 30; i++) sets.add(new HashSet<>(sc.crits));
            after = usedAfterGc();
            double perSet = (after - before) / 30.0;
            System.out.printf(Locale.ROOT, "memory per player, %,d criteria: index %.2f MB, vanilla listener set %.2f MB%n",
                    sc.crits.size(), perIndex / 1048576.0, perSet / 1048576.0);
            if (keep.size() + sets.size() == 0) System.out.println();
        }

        StringBuilder rcsv = new StringBuilder("recipes,impl,ms\n");
        for (int recipes : new int[]{1_300, 20_000}) {
            for (int w = 0; w < 2; w++) { recipeBurst(recipes, false); recipeBurst(recipes, true); }
            long[] van = new long[5], idx = new long[5];
            for (int run = 0; run < 5; run++) { van[run] = recipeBurst(recipes, false); idx[run] = recipeBurst(recipes, true); }
            double vms = median(van) / 1e6, ims = median(idx) / 1e6;
            System.out.printf(Locale.ROOT, "recipe burst %,6d recipes: vanilla/cerulean %9.2f ms, achiopt %7.2f ms%n", recipes, vms, ims);
            rcsv.append(String.format(Locale.ROOT, "%d,Vanilla / Cerulean,%.3f%n%d,AchiOpt 3.0,%.3f%n", recipes, vms, recipes, ims));
        }
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of(args.length > 0 ? args[0] : "inventory.csv"), csv);
            java.nio.file.Files.writeString(java.nio.file.Path.of(args.length > 1 ? args[1] : "recipes.csv"), rcsv);
        } catch (java.io.IOException ex) {
            throw new RuntimeException(ex);
        }
    }
}
