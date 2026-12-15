# Achievement Optimizer 3.0

**Advancement checks that cost almost nothing, without skipping a single one.**

Every time an item in a player's inventory changes, vanilla Minecraft re-checks **every** unfinished inventory
advancement of that player. In vanilla that is about 1,500 criteria, most of them recipe unlocks. In a big modpack it
is tens of thousands. Each unlocked recipe also re-checks every recipe advancement. On a busy server you feel it on
every pickup, every crafted item, every chest you open and every player join.

Achievement Optimizer 3.0 changes how those checks are dispatched. It only tests the criteria that can possibly
match. **The result is exactly what vanilla would grant**: no throttling, no skipped ticks, no lost or delayed
advancements.

![Cost of one inventory change](https://raw.githubusercontent.com/bigenergy/achievement-optimizer/26.1.2/docs/images/achiopt-inventory-cost.png)

## What it does

| Feature | Effect |
|---|---|
| **Indexed inventory trigger** | Criteria are indexed by item. Picking up cobblestone tests the few criteria that want cobblestone, not all of them. |
| **Lazy slot counting** | Vanilla counts every inventory slot on every change. AchiOpt skips the count unless a criterion being tested has a slot condition. |
| **One-pass multi-item checks** | "Have X and Y" criteria scan the inventory once, with no list copies or `removeIf`. |
| **Indexed recipe trigger** | Unlocking a recipe tests only the advancements waiting for that recipe. `/recipe give @a *`, join rewards and quest rewards no longer freeze the server. |
| **Lazy loot contexts** | For every advancement trigger, modded ones included, the player loot context is only built when a criterion has player conditions to test. |
| **No pointless saves** | Unchanged advancement progress is no longer re-encoded and rewritten to disk on every autosave. |
| **Optional: drop recipe advancements** | One switch removes every recipe-unlock advancement, which is often 90% of a modpack's advancements. You can also blacklist advancements by pattern. Both are off by default. |
| **`/achiopt` command** | Live statistics: checks done vs. what vanilla would have done, saves skipped, and the size of your own index. |

Everything runs on the server. Clients don't need the mod, and it works in singleplayer too.

## Benchmarks

One simulated player session is replayed against vanilla, Cerulean 2.0 and Achievement Optimizer 3.0, with the same events for all three. The trigger logic is modelled from the game code and Cerulean's source; AchiOpt runs its real index. Method and source are in [`docs/benchmark`](https://github.com/bigenergy/achievement-optimizer/tree/26.1.2/docs/benchmark).

|  | Vanilla | Cerulean 2.0 | **Achievement Optimizer 3.0** |
|---|---|---|---|
| Time per inventory change, vanilla advancements (1,505 criteria) | 17.4 µs | 0.72 µs | **0.04 µs** |
| Time per inventory change, big modpack (20,520 criteria) | 413.6 µs | 12.2 µs | **0.56 µs** |
| Criteria tested per inventory change (modpack) | 20,366.8 | 553.0 | **8.2** |
| Advancements granted in the modpack session | 244 | 225 | **244** |
| Unlock all 1,300 recipes at once | 7.3 ms | 7.3 ms | **0.7 ms** |
| Unlock all 20,000 recipes at once | 3.9 s | 3.9 s | **3.7 ms** |
| Extra memory per online player (20,520 criteria) | n/a | n/a | 2.5 MB |

Cerulean is fast mostly because it skips calls, including calls that should have granted an advancement. Achievement Optimizer is faster still while processing every event.

![Advancements granted in the same session](https://raw.githubusercontent.com/bigenergy/achievement-optimizer/26.1.2/docs/images/achiopt-correctness.png)

![Unlocking every recipe at once](https://raw.githubusercontent.com/bigenergy/achievement-optimizer/26.1.2/docs/images/achiopt-recipe-unlock.png)

## Achievement Optimizer vs. Cerulean

|  | Vanilla | Cerulean 2.0 | **Achievement Optimizer 3.0** |
|---|---|---|---|
| Inventory change | tests every criterion | lets 1 in 5 calls per item through, filters the rest, then tests every criterion | **tests only criteria for the changed item** |
| Every advancement granted like vanilla | yes | **no**: dropped calls are never replayed, and emptied or shrinking stacks are ignored | **yes**, checked against vanilla in the benchmark |
| Recipe unlocks | tests every recipe advancement per recipe | not optimized | **indexed by recipe** |
| Other triggers | builds a loot context on every call | not optimized | **built only when needed** |
| Advancement saves | rewritten on every autosave | not optimized | **only when progress changed** |
| Remove recipe advancements / blacklist | no | no | **yes (opt-in)** |
| Statistics command | no | no | **`/achiopt`** |
| Config changes without restart | n/a | no, read once at startup | **yes**; filters apply on `/reload` |
| Extra dependencies | n/a | none | Architectury API (+ Forge Config API Port on Fabric) on 1.21.1 and 26.1.2; none on 1.20.1 Forge |

Don't install both. They hook the same trigger, and Achievement Optimizer already covers what Cerulean and Icterine do.

## Versions

| Minecraft | Loaders |
|---|---|
| 26.1.2 | Fabric, NeoForge |
| 1.21.1 | Fabric, NeoForge |
| 1.20.1 | Forge |

Requirements on 1.21.1 and 26.1.2: [Architectury API](https://modrinth.com/mod/architectury-api). On Fabric you also need
[Forge Config API Port](https://modrinth.com/mod/forge-config-api-port) and Fabric API.

## Config

`config/achiopt-common.toml` (1.20.1: `config/achievement_optimizer/Achievement-Optimizer.toml`)

| Option | Default | |
|---|---|---|
| `triggers.indexInventoryTrigger` | `true` | Indexed `inventory_changed` dispatch and lazy slot counting |
| `triggers.indexRecipeTrigger` | `true` | Indexed `recipe_unlocked` dispatch |
| `triggers.lazyLootContext` | `true` | Build the player loot context only when a criterion needs it (all triggers) |
| `saving.skipUnchangedSaves` | `true` | Skip writing advancement files that did not change |
| `advancements.disableRecipeAdvancements` | `false` | Remove all `*:recipes/...` advancements. Crafting still works; the recipe book just stops auto-unlocking. |
| `advancements.disabledAdvancements` | `[]` | Advancement ids to remove, `*` wildcard, e.g. `"somemod:*"` |

Trigger and save options apply immediately. Advancement filters apply on `/reload` or restart.

## Commands

* `/achiopt` (permission level 2): statistics since start. It shows checks done vs. vanilla, slot scans and loot
  contexts skipped, saves skipped, and your own index size.
* `/achiopt reset`: reset the statistics.

## FAQ

**Will players miss advancements?** No. Versions 1.x–2.x of this mod skipped checks every few ticks. 3.0 removed
that completely. Every inventory change is still processed, and a criterion is only left out when it cannot match
that change.

**Does it work with modded advancements and triggers?** Yes. Modded advancements that use `inventory_changed` or
`recipe_unlocked` are indexed automatically. Modded item predicates the index can't read are tested on every event,
exactly like vanilla. The lazy loot context applies to every trigger.

**Why are there still a few checks per event?** Criteria without an item (for example "10 occupied slots") can match
any change, so they are still tested every time, as in vanilla.

**My log says "Ignored advancement ... doesn't exist anymore" after enabling `disableRecipeAdvancements`.** That's
vanilla cleaning old progress for the removed advancements. It shows once per player and is harmless.

---

Issues and suggestions: [GitHub](https://github.com/bigenergy/achievement-optimizer/issues)
