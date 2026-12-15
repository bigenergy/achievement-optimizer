package com.bigenergy.achiopt.core;

import com.bigenergy.achiopt.AchievementOptimizer;
import com.bigenergy.achiopt.config.AchiOptConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Removes advancements before the server builds the advancement tree.
 * Opt-in: by default nothing is removed.
 */
public final class AdvancementFilter {

    private AdvancementFilter() {
    }

    /**
     * @param advancements advancement id ({@code namespace:path} via toString) to data, as loaded from data packs
     * @return the same map if nothing is removed, otherwise a filtered copy
     */
    public static <K, V> Map<K, V> filter(Map<K, V> advancements) {
        boolean noRecipes = AchiOptConfig.disableRecipeAdvancements();
        List<Pattern> patterns = compile(AchiOptConfig.disabledAdvancements());
        AchiOptStats.advancementsDisabled = 0;
        AchiOptStats.recipeAdvancementsDisabled = 0;
        if (!noRecipes && patterns.isEmpty()) {
            return advancements;
        }

        Map<K, V> kept = new LinkedHashMap<>(advancements.size());
        int recipes = 0;
        int other = 0;
        for (Map.Entry<K, V> entry : advancements.entrySet()) {
            String id = String.valueOf(entry.getKey());
            if (noRecipes && isRecipeAdvancement(id)) {
                recipes++;
                continue;
            }
            if (matchesAny(patterns, id)) {
                other++;
                continue;
            }
            kept.put(entry.getKey(), entry.getValue());
        }
        AchiOptStats.recipeAdvancementsDisabled = recipes;
        AchiOptStats.advancementsDisabled = recipes + other;
        if (recipes + other > 0) {
            AchievementOptimizer.LOGGER.info("[AchiOpt] Disabled {} advancements ({} recipe unlock advancements, {} by pattern)",
                    recipes + other, recipes, other);
        }
        return kept;
    }

    /** {@code any:recipes/...} except the tree roots, so modded recipe trees keep a valid parent. */
    static boolean isRecipeAdvancement(String id) {
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        return path.startsWith("recipes/") && !path.equals("recipes/root");
    }

    private static boolean matchesAny(List<Pattern> patterns, String id) {
        for (Pattern pattern : patterns) {
            if (pattern.matcher(id).matches()) {
                return true;
            }
        }
        return false;
    }

    /** {@code *} matches anything, everything else is literal. Ids without a namespace mean {@code minecraft:}. */
    static List<Pattern> compile(List<? extends String> globs) {
        List<Pattern> out = new ArrayList<>();
        for (String raw : globs) {
            if (raw == null) {
                continue;
            }
            String glob = raw.trim();
            if (glob.isEmpty()) {
                continue;
            }
            if (glob.indexOf(':') < 0) {
                glob = "minecraft:" + glob;
            }
            String[] parts = glob.split("\\*", -1);
            StringBuilder regex = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    regex.append(".*");
                }
                regex.append(Pattern.quote(parts[i]));
            }
            out.add(Pattern.compile(regex.toString()));
        }
        return out;
    }
}
