package com.craisinlord.heimlich.neoforge;

import com.craisinlord.heimlich.core.ChunkWaits;
import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.craisinlord.heimlich.neoforge.guard.Guards.Guard;
import com.craisinlord.heimlich.neoforge.guard.ModFixes;
import com.craisinlord.heimlich.neoforge.guard.OffThread;
import com.craisinlord.heimlich.neoforge.guard.PreWarm;
import com.craisinlord.heimlich.neoforge.guard.SameFiles;
import com.craisinlord.heimlich.neoforge.guard.Structures;
import com.craisinlord.heimlich.neoforge.mixin.HeimlichMixinPlugin;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

public final class HeimlichCommands {
    private static final List<Guard> SHOWN = List.of(Guard.COMPARATORS, Guard.MACHINES, Guard.MACHINE_REACH, Guard.HOLLOWMARCH_STRUCTURES, Guard.OFF_THREAD, Guard.FTB_QUESTS, Guard.PORTALS, Guard.MOD_FIXES);

    private HeimlichCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("heimlich")
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("guard").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(SHOWN.stream().map(HeimlichCommands::id), builder))
                                .then(Commands.literal("on").executes(context -> set(context, true)))
                                .then(Commands.literal("off").executes(context -> set(context, false))))));
    }

    private static int status(CommandSourceStack source) {
        line(source, Component.literal("The Heimlich").withStyle(ChatFormatting.BOLD));
        for (Guard guard : SHOWN) {
            boolean on = Guards.on(guard);
            line(source, Component.literal(id(guard) + ": ")
                    .append(Component.literal(on ? "on" : "off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                    .append(Component.literal(steps(guard))));
        }
        ChunkWaits.Totals waits = Heimlich.WAITS.totals();
        line(source, Component.literal(String.format(Locale.ROOT, "Freezes this session: %d, %d over 1 s", Heimlich.freezes(), Heimlich.longFreezes())));
        line(source, Component.literal(String.format(Locale.ROOT, "Chunk waits over 50 ms this session: %d, %.1f s in all, worst %.1f s",
                waits.count(), waits.totalMs() / 1000.0, waits.worstMs() / 1000.0)));
        int applied = HeimlichMixinPlugin.applied();
        int expected = HeimlichMixinPlugin.expected();
        line(source, Component.literal("Hooks in use: " + applied + " of " + expected + (applied == expected ? "" : ", the rest attach when the game first needs them")));
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> context, boolean on) {
        String id = StringArgumentType.getString(context, "id").toUpperCase(Locale.ROOT);
        Guard guard = SHOWN.stream().filter(g -> g.name().equals(id)).findFirst().orElse(null);
        if (guard == null) {
            context.getSource().sendFailure(Component.literal("Unknown guard " + id.toLowerCase(Locale.ROOT) + ". Use " + SHOWN.stream().map(HeimlichCommands::id).collect(java.util.stream.Collectors.joining(", ")) + "."));
            return 0;
        }
        Guards.set(guard, on);
        context.getSource().sendSuccess(() -> Component.literal(id(guard) + " " + (on ? "on" : "off") + " until the server stops"), true);
        return 1;
    }

    private static String id(Guard guard) {
        return guard.name().toLowerCase(Locale.ROOT);
    }

    private static String steps(Guard guard) {
        return switch (guard) {
            case COMPARATORS -> ", comparator updates postponed " + Guards.comparatorsPostponed();
            case MACHINES, MACHINE_REACH -> ", machine ticks held (machines and machine_reach together) " + Guards.ticksHeld();
            case HOLLOWMARCH_STRUCTURES -> ", scans postponed " + Structures.postponed();
            case OFF_THREAD -> String.format(Locale.ROOT, ", already loaded %d, handed back %d (callers waited %.1f s), fell back %d; server thread waited for other threads %d times, %.1f s",
                    OffThread.present(), OffThread.handed(), OffThread.handedSeconds(), OffThread.fallbacks(), OffThread.postedWaits(), OffThread.postedSeconds());
            case FTB_QUESTS -> ", writes skipped " + SameFiles.skipped() + ", written " + SameFiles.written();
            case PORTALS -> ", portal destinations warmed " + PreWarm.portals();
            case MOD_FIXES -> ", chunk loads skipped " + ModFixes.skipped();
            default -> "";
        };
    }

    private static void line(CommandSourceStack source, Component text) {
        source.sendSuccess(() -> text, false);
    }
}
