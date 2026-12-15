# Benchmark

`AchiOptBench.java` replays one simulated player session against three implementations of the
`inventory_changed` trigger, plus a `/recipe give @s *` burst for `recipe_unlocked`:

* **Vanilla**: `InventoryChangeTrigger.trigger` slot counting, `SimpleCriterionTrigger.trigger` and
  `TriggerInstance.matches` (copy + `removeIf` for multi-item criteria), modelled from the 26.1.2 bytecode.
* **Cerulean 2.0.0** with its default config: the per-item 1-in-5 skip counter, the emptied/decreased/threshold
  filters, and the quick reject in `matches` (count gate via `previousStackSize`, `synchronized Config.get()`), taken
  from its source.
* **AchiOpt 3.0**: the real `ListenerIndex` from this repository and the same dispatch rules as `CriteriaDispatcher`.

All three get exactly the same stream of slot changes. The session covers pickups (with mining-style streaks of the
same item), using and placing items, moving stacks and dropping stacks. Criteria cover recipe-unlock style
single-item criteria (some with tags), "obtain N of X", "have X and Y", and slot-count criteria. The benchmark also
checks that AchiOpt grants exactly the same advancements as vanilla on 20 more random sessions.

This measures the trigger logic, not a whole server tick. Loot-context construction and real `ItemPredicate` costs
(components, tags) are left out, which favours vanilla and Cerulean.

```powershell
javac -d out AchiOptBench.java ..\..\common\src\main\java\com\bigenergy\achiopt\core\ListenerIndex.java
java -Xmx3g -cp out AchiOptBench inventory.csv recipes.csv
python charts.py . ..\images
```
