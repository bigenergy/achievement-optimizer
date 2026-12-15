package com.bigenergy.achiopt.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

public final class AchiOptConfig {
    public static final ForgeConfigSpec COMMON_CONFIG;

    public static final ForgeConfigSpec.BooleanValue INDEX_INVENTORY_TRIGGER;
    public static final ForgeConfigSpec.BooleanValue INDEX_RECIPE_TRIGGER;
    public static final ForgeConfigSpec.BooleanValue LAZY_LOOT_CONTEXT;
    public static final ForgeConfigSpec.BooleanValue SKIP_UNCHANGED_SAVES;
    public static final ForgeConfigSpec.BooleanValue DISABLE_RECIPE_ADVANCEMENTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DISABLED_ADVANCEMENTS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("Criterion trigger optimizations.",
                        "They keep vanilla results: no advancement is skipped, delayed or granted differently.",
                        "Changes apply immediately.")
                .push("triggers");
        INDEX_INVENTORY_TRIGGER = builder
                .comment("Index 'inventory_changed' criteria by item. An inventory change only checks the criteria",
                        "that can match the changed item, instead of every criterion of the player.",
                        "Slot counting is also skipped when no checked criterion needs it.")
                .define("indexInventoryTrigger", true);
        INDEX_RECIPE_TRIGGER = builder
                .comment("Index 'recipe_unlocked' criteria by recipe id. Unlocking many recipes at once",
                        "(join, /recipe give, quest rewards) no longer checks every recipe advancement per recipe.")
                .define("indexRecipeTrigger", true);
        LAZY_LOOT_CONTEXT = builder
                .comment("Only build the player loot context for a criterion trigger when a criterion",
                        "actually has player conditions to test. Applies to every criterion trigger, modded ones included.")
                .define("lazyLootContext", true);
        builder.pop();

        builder.comment("Player advancement saving.").push("saving");
        SKIP_UNCHANGED_SAVES = builder
                .comment("Do not rewrite a player's advancement file on autosave when their progress did not change.")
                .define("skipUnchangedSaves", true);
        builder.pop();

        builder.comment("Opt-in advancement removal. Changes apply on /reload or restart.",
                        "On the first login afterwards the log lists the removed advancements once per player; that is harmless.")
                .push("advancements");
        DISABLE_RECIPE_ADVANCEMENTS = builder
                .comment("Remove recipe unlock advancements (every 'namespace:recipes/...' except the roots).",
                        "These are usually most of the advancements in a modpack. Recipes still work and can be crafted,",
                        "but the recipe book no longer unlocks them automatically when you pick up items.")
                .define("disableRecipeAdvancements", false);
        DISABLED_ADVANCEMENTS = builder
                .comment("Advancement ids to remove. '*' is a wildcard, an id without a namespace means 'minecraft:'.",
                        "Examples: \"somemod:*\", \"minecraft:adventure/*\". Children of a removed advancement are removed too.")
                .defineListAllowEmpty(List.of("disabledAdvancements"), List::of, o -> o instanceof String);
        builder.pop();

        COMMON_CONFIG = builder.build();
    }

    private AchiOptConfig() {
    }

    public static boolean indexInventory() {
        return get(INDEX_INVENTORY_TRIGGER);
    }

    public static boolean indexRecipes() {
        return get(INDEX_RECIPE_TRIGGER);
    }

    public static boolean lazyContext() {
        return get(LAZY_LOOT_CONTEXT);
    }

    public static boolean skipSaves() {
        return get(SKIP_UNCHANGED_SAVES);
    }

    public static boolean disableRecipeAdvancements() {
        return get(DISABLE_RECIPE_ADVANCEMENTS);
    }

    public static List<? extends String> disabledAdvancements() {
        try {
            return DISABLED_ADVANCEMENTS.get();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** Falls back to the default when the config file is not loaded yet. */
    private static boolean get(ForgeConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            return value.getDefault();
        }
    }
}
