package com.bigenergy.achiopt.core;

/**
 * Counters shown by {@code /achiopt}. Written from the server thread only.
 */
public final class AchiOptStats {
    public static long since = System.currentTimeMillis();

    public static long inventoryEvents;
    /** Listener checks vanilla would have done for those events. */
    public static long inventoryVanillaChecks;
    /** Listener checks actually done. */
    public static long inventoryChecks;
    /** Events handled without the full inventory slot count. */
    public static long slotScansSkipped;

    public static long recipeEvents;
    public static long recipeVanillaChecks;
    public static long recipeChecks;

    /** Loot contexts vanilla would have built but we did not need. */
    public static long lootContextsSkipped;

    public static long savesWritten;
    public static long savesSkipped;

    public static long indexBuilds;

    public static int advancementsDisabled;
    public static int recipeAdvancementsDisabled;

    private AchiOptStats() {
    }

    public static void reset() {
        since = System.currentTimeMillis();
        inventoryEvents = 0;
        inventoryVanillaChecks = 0;
        inventoryChecks = 0;
        slotScansSkipped = 0;
        recipeEvents = 0;
        recipeVanillaChecks = 0;
        recipeChecks = 0;
        lootContextsSkipped = 0;
        savesWritten = 0;
        savesSkipped = 0;
        indexBuilds = 0;
    }
}
