package com.bigenergy.achiopt.command;

import com.bigenergy.achiopt.core.AchiOptStats;
import com.bigenergy.achiopt.core.IndexedTrigger;
import com.bigenergy.achiopt.core.ListenerIndex;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Set;

/** {@code /achiopt} - what the optimizations saved since start (or the last {@code /achiopt reset}). */
public final class AchiOptCommand {

    private AchiOptCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("achiopt")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> stats(context.getSource()))
                .then(Commands.literal("stats").executes(context -> stats(context.getSource())))
                .then(Commands.literal("reset").executes(context -> {
                    AchiOptStats.reset();
                    context.getSource().sendSuccess(() -> Component.literal("[AchiOpt] Statistics reset.")
                            .withStyle(ChatFormatting.GREEN), true);
                    return 1;
                })));
    }

    private static int stats(CommandSourceStack source) {
        long seconds = Math.max(1, (System.currentTimeMillis() - AchiOptStats.since) / 1000);
        send(source, Component.literal("[AchiOpt] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("statistics for the last " + duration(seconds)).withStyle(ChatFormatting.WHITE)));

        send(source, header("inventory_changed: ", AchiOptStats.inventoryEvents + " events"));
        send(source, line("criteria checked", AchiOptStats.inventoryChecks, AchiOptStats.inventoryVanillaChecks));
        send(source, plain("  inventory slot scans skipped: " + fmt(AchiOptStats.slotScansSkipped)));

        send(source, header("recipe_unlocked: ", AchiOptStats.recipeEvents + " events"));
        send(source, line("criteria checked", AchiOptStats.recipeChecks, AchiOptStats.recipeVanillaChecks));

        send(source, plain("Loot contexts not built: " + fmt(AchiOptStats.lootContextsSkipped)));
        long saves = AchiOptStats.savesWritten + AchiOptStats.savesSkipped;
        send(source, plain("Advancement saves skipped (unchanged): " + fmt(AchiOptStats.savesSkipped) + " of " + fmt(saves)));
        if (AchiOptStats.advancementsDisabled > 0) {
            send(source, plain("Advancements disabled by config: " + fmt(AchiOptStats.advancementsDisabled)
                    + " (" + fmt(AchiOptStats.recipeAdvancementsDisabled) + " recipe unlocks)"));
        }

        ServerPlayer player = source.getPlayer();
        if (player != null) {
            send(source, index("Your inventory index", CriteriaTriggers.INVENTORY_CHANGED, player));
            send(source, index("Your recipe index", CriteriaTriggers.RECIPE_UNLOCKED, player));
        }
        return 1;
    }

    private static MutableComponent index(String title, Object trigger, ServerPlayer player) {
        IndexedTrigger indexed = (IndexedTrigger) trigger;
        Set<?> listeners = indexed.achiopt$listeners(player.getAdvancements());
        ListenerIndex<?, ?> index = indexed.achiopt$index(player.getAdvancements());
        int total = listeners == null ? 0 : listeners.size();
        if (index == null) {
            return plain(title + ": " + fmt(total) + " criteria, not built yet");
        }
        return plain(title + ": " + fmt(total) + " criteria in " + fmt(index.keyCount()) + " keys, "
                + fmt(index.genericCount()) + " checked on every event");
    }

    private static MutableComponent header(String name, String value) {
        return Component.literal(name).withStyle(ChatFormatting.AQUA)
                .append(Component.literal(value).withStyle(ChatFormatting.WHITE));
    }

    private static MutableComponent line(String name, long done, long vanilla) {
        MutableComponent out = plain("  " + name + ": " + fmt(done) + " (vanilla: " + fmt(vanilla) + ")");
        if (vanilla > 0) {
            double saved = 100.0 * (vanilla - done) / vanilla;
            out.append(Component.literal(String.format(Locale.ROOT, " -%.1f%%", saved)).withStyle(ChatFormatting.GREEN));
        }
        return out;
    }

    private static MutableComponent plain(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    private static void send(CommandSourceStack source, Component component) {
        source.sendSuccess(() -> component, false);
    }

    private static String fmt(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String duration(long seconds) {
        long h = seconds / 3600;
        long m = seconds % 3600 / 60;
        long s = seconds % 60;
        return h > 0 ? h + "h " + m + "m" : m > 0 ? m + "m " + s + "s" : s + "s";
    }
}
