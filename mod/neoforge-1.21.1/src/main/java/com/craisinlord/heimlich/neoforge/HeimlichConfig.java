package com.craisinlord.heimlich.neoforge;

import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.craisinlord.heimlich.neoforge.guard.Guards.Guard;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class HeimlichConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue COMPARATORS;
    private static final ModConfigSpec.BooleanValue BLOCK_ENTITIES;
    private static final ModConfigSpec.BooleanValue LEARNED_REACH;
    private static final ModConfigSpec.BooleanValue KNOWN_MODS;
    private static final ModConfigSpec.BooleanValue OFF_THREAD;
    private static final ModConfigSpec.BooleanValue SAME_FILES;
    private static final ModConfigSpec.BooleanValue PORTALS;
    private static final ModConfigSpec.BooleanValue MOD_FIXES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Guards stop the server from waiting for chunks. Changes apply when the file is saved.",
                "The JVM argument -Dheimlich.guards=P1,P2,... or none overrides this file.").push("guards");
        COMPARATORS = builder.comment("P1. Comparator updates beside loading chunks are postponed and repeated when the chunk is ready.")
                .define("comparators", true);
        BLOCK_ENTITIES = builder.comment("P2. Machines skip their tick while a neighbouring chunk is still loading, at most 60 s.")
                .define("block_entities", true);
        LEARNED_REACH = builder.comment("P3. Machines that waited for a chunk further away check that chunk first next time. Needs block_entities.")
                .define("learned_reach", true);
        KNOWN_MODS = builder.comment("P10. Hollowmarch structure mob events wait until the whole structure is loaded instead of loading it on the server thread.")
                .define("known_mods", true);
        OFF_THREAD = builder.comment("P11. A chunk asked for by another thread, such as a mod's structure search, loads without the server waiting for it. The asking thread waits instead.")
                .define("off_thread_chunks", false);
        SAME_FILES = builder.comment("P12. FTB Library files, such as FTB Quests chapters, are not rewritten when their content has not changed.")
                .define("ftb_files", true);
        PORTALS = builder.comment("P17. While a player waits in a Nether portal, the chunks around the destination start loading in the background. Roughly halves the portal freeze in tests.")
                .define("portal_prewarm", true);
        MOD_FIXES = builder.comment("P21. Known chunk loads in single mods are skipped when the chunk is not loaded: Malisis Doors rusty hatch, MFFS projector light, Create Cybernetics mansion scan, Alex's Caves relicheirus goal, Hollowmarch obelisk checks, Weather2 storm biome reads.")
                .define("mod_fixes", true);
        builder.pop();
        SPEC = builder.build();
    }

    private HeimlichConfig() {
    }

    static void apply() {
        if (System.getProperty("heimlich.guards") != null || !SPEC.isLoaded()) {
            return;
        }
        Guards.set(Guard.P1, COMPARATORS.get());
        Guards.set(Guard.P2, BLOCK_ENTITIES.get());
        Guards.set(Guard.P3, LEARNED_REACH.get());
        Guards.set(Guard.P10, KNOWN_MODS.get());
        Guards.set(Guard.P11, OFF_THREAD.get());
        Guards.set(Guard.P12, SAME_FILES.get());
        Guards.set(Guard.P17, PORTALS.get());
        Guards.set(Guard.P21, MOD_FIXES.get());
    }
}
