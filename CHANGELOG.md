# Changelog

## 3.0.0

This is a complete rewrite. Advancement checks are now much faster than in 2.x, and the mod grants exactly the same
advancements as vanilla: nothing is skipped, throttled or delayed any more.

Available for Minecraft 26.1.2 (Fabric, NeoForge), 1.21.1 (Fabric, NeoForge) and 1.20.1 (Forge).

### Performance

- **Inventory changes:** each player gets an index of `inventory_changed` criteria keyed by item. An inventory change
  only tests the criteria that want the changed item, plus criteria with no item condition. In a simulated modpack
  with 20,000 criteria, one inventory change costs about 700x less server time than in vanilla.
- **Slot counting:** full, empty and occupied slots are only counted when a tested criterion has a slot condition.
- **Multi-item criteria** ("have X and Y"): the inventory is scanned once, with no list copies. Each criterion is
  tested once when it starts listening, then only when one of its items changes.
- **Recipe unlocks:** `recipe_unlocked` criteria are indexed by recipe. In the simulated benchmark, unlocking 20,000
  recipes at once (`/recipe give`, join rewards, quest rewards) takes 3.7 ms instead of 3.9 s.
- **Loot contexts:** for every advancement trigger, modded ones included, the player loot context is only built when
  a criterion has player conditions to test.
- **Saves:** advancement progress that did not change is no longer re-encoded and rewritten on every autosave.

### New

- `advancements.disableRecipeAdvancements` removes all recipe-unlock advancements (`*:recipes/...`). Off by default.
- `advancements.disabledAdvancements` is a blacklist of advancement ids with a `*` wildcard, e.g. `"somemod:*"`.
- `/achiopt` (permission level 2) shows live statistics: checks done compared to vanilla, slot scans and loot
  contexts skipped, saves skipped, and the size of your own index. `/achiopt reset` clears them.
- Each optimization can be switched off on its own in the config (`[triggers]` and `[saving]`). These switches apply
  without a restart; advancement filters apply on `/reload`.

### Removed

- `skipTicksAdvancements` and `ignoreEmptyStacks` are gone. They saved time by skipping checks, which could delay or
  lose advancements; 3.0 is faster without them. The old keys in existing config files are ignored.

### Notes

- Server-side only: clients don't need the mod.
- Don't use it together with Cerulean or Icterine. They patch the same trigger, and this mod covers what they do.
