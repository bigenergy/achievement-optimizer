package com.bigenergy.achiopt.config;

import com.bigenergy.achiopt.Achiopt;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class AchiOptConfig {
    public final ModConfigSpec.BooleanValue indexInventoryTrigger;
    public final ModConfigSpec.BooleanValue indexRecipeTrigger;
    public final ModConfigSpec.BooleanValue lazyLootContext;
    public final ModConfigSpec.BooleanValue skipUnchangedSaves;
    public final ModConfigSpec.BooleanValue disableRecipeAdvancements;
    public final ModConfigSpec.ConfigValue<List<? extends String>> disabledAdvancements;

    public AchiOptConfig(ModConfigSpec.Builder builder) {
        builder.comment("Criterion trigger optimizations.",
                        "They keep vanilla results: no advancement is skipped, delayed or granted differently.",
                        "Changes apply immediately.")
                .push("triggers");
        indexInventoryTrigger = builder
                .comment("Index 'inventory_changed' criteria by item. An inventory change only checks the criteria",
                        "that can match the changed item, instead of every criterion of the player.",
                        "Slot counting is also skipped when no checked criterion needs it.")
                .define("indexInventoryTrigger", true);
        indexRecipeTrigger = builder
                .comment("Index 'recipe_unlocked' criteria by recipe id. Unlocking many recipes at once",
                        "(join, /recipe give, quest rewards) no longer checks every recipe advancement per recipe.")
                .define("indexRecipeTrigger", true);
        lazyLootContext = builder
                .comment("Only build the player loot context for a criterion trigger when a criterion",
                        "actually has player conditions to test. Applies to every criterion trigger, modded ones included.")
                .define("lazyLootContext", true);
        builder.pop();

        builder.comment("Player advancement saving.").push("saving");
        skipUnchangedSaves = builder
                .comment("Do not rewrite a player's advancement file on autosave when their progress did not change.")
                .define("skipUnchangedSaves", true);
        builder.pop();

        builder.comment("Opt-in advancement removal. Changes apply on /reload or restart.",
                        "On the first login afterwards the log lists the removed advancements once per player; that is harmless.")
                .push("advancements");
        disableRecipeAdvancements = builder
                .comment("Remove recipe unlock advancements (every 'namespace:recipes/...' except the roots).",
                        "These are usually most of the advancements in a modpack. Recipes still work and can be crafted,",
                        "but the recipe book no longer unlocks them automatically when you pick up items.")
                .define("disableRecipeAdvancements", false);
        disabledAdvancements = builder
                .comment("Advancement ids to remove. '*' is a wildcard, an id without a namespace means 'minecraft:'.",
                        "Examples: \"somemod:*\", \"minecraft:adventure/*\". Children of a removed advancement are removed too.")
                .defineListAllowEmpty("disabledAdvancements", List.of(), () -> "", o -> o instanceof String);
        builder.pop();
    }

    public static boolean indexInventory() {
        return get(Achiopt.CONFIG.indexInventoryTrigger);
    }

    public static boolean indexRecipes() {
        return get(Achiopt.CONFIG.indexRecipeTrigger);
    }

    public static boolean lazyContext() {
        return get(Achiopt.CONFIG.lazyLootContext);
    }

    public static boolean skipSaves() {
        return get(Achiopt.CONFIG.skipUnchangedSaves);
    }

    public static boolean disableRecipeAdvancements() {
        return get(Achiopt.CONFIG.disableRecipeAdvancements);
    }

    public static List<? extends String> disabledAdvancements() {
        try {
            return Achiopt.CONFIG.disabledAdvancements.get();
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** Falls back to the default when the config file is not loaded yet. */
    private static boolean get(ModConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (RuntimeException e) {
            return value.getDefault();
        }
    }
}
