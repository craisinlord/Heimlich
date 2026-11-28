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
    private static final List<Guard> SHOWN = List.of(Guard.P1, Guard.P2, Guard.P3, Guard.P10, Guard.P11, Guard.P12, Guard.P17, Guard.P21);

    private HeimlichCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("heimlich")
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("guard").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(SHOWN.stream().map(Enum::name), builder))
                                .then(Commands.literal("on").executes(context -> set(context, true)))
                                .then(Commands.literal("off").executes(context -> set(context, false))))));
    }

    private static int status(CommandSourceStack source) {
        line(source, Component.literal("The Heimlich").withStyle(ChatFormatting.BOLD));
        for (Guard guard : SHOWN) {
            boolean on = Guards.on(guard);
            line(source, Component.literal(guard.name() + " " + name(guard) + ": ")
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
            context.getSource().sendFailure(Component.literal("Unknown guard " + id + ". Use P1, P2, P3, P10, P11, P12, P17 or P21."));
            return 0;
        }
        Guards.set(guard, on);
        context.getSource().sendSuccess(() -> Component.literal(guard.name() + " " + name(guard) + " " + (on ? "on" : "off") + " until the server stops"), true);
        return 1;
    }

    private static String name(Guard guard) {
        return switch (guard) {
            case P1 -> "comparators";
            case P2 -> "machines beside loading chunks";
            case P3 -> "learned reach";
            case P10 -> "Hollowmarch structure scans";
            case P11 -> "chunk requests from other threads";
            case P12 -> "unchanged FTB files";
            case P17 -> "portal pre-warm";
            case P21 -> "known mod chunk loads";
            default -> guard.name();
        };
    }

    private static String steps(Guard guard) {
        return switch (guard) {
            case P1 -> ", comparator updates postponed " + Guards.comparatorsPostponed();
            case P2, P3 -> ", machine ticks held (P2 and P3 together) " + Guards.ticksHeld();
            case P10 -> ", scans postponed " + Structures.postponed();
            case P11 -> String.format(Locale.ROOT, ", already loaded %d, handed back %d (callers waited %.1f s), fell back %d; server thread waited for other threads %d times, %.1f s",
                    OffThread.present(), OffThread.handed(), OffThread.handedSeconds(), OffThread.fallbacks(), OffThread.postedWaits(), OffThread.postedSeconds());
            case P12 -> ", writes skipped " + SameFiles.skipped() + ", written " + SameFiles.written();
            case P17 -> ", portal destinations warmed " + PreWarm.portals();
            case P21 -> ", chunk loads skipped " + ModFixes.skipped();
            default -> "";
        };
    }

    private static void line(CommandSourceStack source, Component text) {
        source.sendSuccess(() -> text, false);
    }
}
