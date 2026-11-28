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
                "The JVM argument -Dheimlich.guards=comparators,machines,... or none overrides this file.").push("guards");
        COMPARATORS = builder.comment("Comparator updates beside loading chunks are postponed and repeated when the chunk is ready.")
                .define("comparators", true);
        BLOCK_ENTITIES = builder.comment("Machines skip their tick while a neighbouring chunk is still loading, at most 60 s.")
                .define("machines", true);
        LEARNED_REACH = builder.comment("Machines that waited for a chunk further away check that chunk first next time. Needs machines.")
                .define("machine_reach", true);
        KNOWN_MODS = builder.comment("Hollowmarch structure mob events wait until the whole structure is loaded instead of loading it on the server thread.")
                .define("hollowmarch_structures", true);
        OFF_THREAD = builder.comment("A chunk asked for by another thread, such as a mod's structure search, loads without the server waiting for it. The asking thread waits instead.")
                .define("off_thread", false);
        SAME_FILES = builder.comment("FTB Library files, such as FTB Quests chapters, are not rewritten when their content has not changed.")
                .define("ftb_quests", true);
        PORTALS = builder.comment("While a player waits in a Nether portal, the chunks around the destination start loading in the background. Roughly halves the portal freeze in tests.")
                .define("portals", true);
        MOD_FIXES = builder.comment("Known chunk loads in single mods are skipped when the chunk is not loaded: Malisis Doors rusty hatch, MFFS projector light, Create Cybernetics mansion scan, Alex's Caves relicheirus goal, Hollowmarch obelisk checks, Weather2 storm biome reads.")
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
        Guards.set(Guard.COMPARATORS, COMPARATORS.get());
        Guards.set(Guard.MACHINES, BLOCK_ENTITIES.get());
        Guards.set(Guard.MACHINE_REACH, LEARNED_REACH.get());
        Guards.set(Guard.HOLLOWMARCH_STRUCTURES, KNOWN_MODS.get());
        Guards.set(Guard.OFF_THREAD, OFF_THREAD.get());
        Guards.set(Guard.FTB_QUESTS, SAME_FILES.get());
        Guards.set(Guard.PORTALS, PORTALS.get());
        Guards.set(Guard.MOD_FIXES, MOD_FIXES.get());
    }
}
