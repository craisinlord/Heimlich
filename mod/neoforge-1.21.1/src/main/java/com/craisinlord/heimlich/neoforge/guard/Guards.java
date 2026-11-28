package com.craisinlord.heimlich.neoforge.guard;

import com.craisinlord.heimlich.core.ChunkRequest;
import com.craisinlord.heimlich.core.ChunkWait;
import com.mojang.logging.LogUtils;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.slf4j.Logger;

public final class Guards {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int POSITIONS_FOR_REACH = 3;
    private static final int MAX_REACH = 2;
    private static final Map<BlockEntityType<?>, Set<BlockPos>> FAR_SEEN = new HashMap<>();
    private static final Set<BlockEntityType<?>> FAR = new HashSet<>();
    private static volatile Set<Guard> active = EnumSet.of(Guard.COMPARATORS, Guard.MACHINES, Guard.MACHINE_REACH, Guard.HOLLOWMARCH_STRUCTURES, Guard.FTB_QUESTS, Guard.PORTALS, Guard.MOD_FIXES);
    private static long held;
    private static long comparators;

    private Guards() {
    }

    public enum Guard {
        COMPARATORS,
        MACHINES,
        MACHINE_REACH,
        HOLLOWMARCH_STRUCTURES,
        OFF_THREAD,
        FTB_QUESTS,
        PORTALS,
        MOD_FIXES,
        LOOSE,
        NO_REPLAY
    }

    public static boolean on(Guard guard) {
        return active.contains(guard);
    }

    public static void disableAll() {
        active = EnumSet.noneOf(Guard.class);
    }

    public static void set(Guard guard, boolean on) {
        EnumSet<Guard> next = EnumSet.noneOf(Guard.class);
        next.addAll(active);
        if (on) {
            next.add(guard);
        } else {
            next.remove(guard);
        }
        active = next;
    }

    public static void startWith(String names) {
        if (names == null || names.isBlank()) {
            return;
        }
        disableAll();
        if (!names.trim().equalsIgnoreCase("none")) {
            enable(names.trim().toUpperCase(Locale.ROOT));
        }
        LOGGER.info("heimlich.guards set, config file ignored. Guards on: {}", active);
    }

    public static void enable(String names) {
        EnumSet<Guard> next = EnumSet.noneOf(Guard.class);
        next.addAll(active);
        for (String name : names.split(",")) {
            String trimmed = name.trim().toUpperCase(Locale.ROOT);
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                next.add(Guard.valueOf(trimmed));
            } catch (IllegalArgumentException e) {
                LOGGER.error("Unknown guard '{}' in heimlich.guards, ignored. Known: {}", trimmed, EnumSet.allOf(Guard.class));
            }
        }
        active = next;
    }

    public static void onChunkWait(ChunkWait wait) {
        ChunkRequest request = wait.request();
        if (request != null && on(Guard.MACHINE_REACH) && wait.source() instanceof BlockEntity blockEntity
                && blockEntity.getLevel() instanceof ServerLevel level
                && level.dimension().location().toString().equals(request.dimension())) {
            ((GuardedLevel) level).heimlich$guards().learn(blockEntity, request.x(), request.z());
        }
    }

    static boolean reachesFar(BlockEntityType<?> type) {
        return !FAR.isEmpty() && FAR.contains(type);
    }

    static void noteReach(BlockEntityType<?> type, BlockPos pos, int distance) {
        if (distance < 2 || distance > MAX_REACH || FAR.contains(type)) {
            return;
        }
        Set<BlockPos> seen = FAR_SEEN.computeIfAbsent(type, ignored -> new HashSet<>());
        seen.add(pos.immutable());
        if (seen.size() >= POSITIONS_FOR_REACH) {
            FAR.add(type);
            FAR_SEEN.remove(type);
        }
    }

    public static void forget() {
        Structures.forget();
        PreWarm.forget();
        FAR.clear();
        FAR_SEEN.clear();
    }

    static void countHeld() {
        held++;
    }

    public static void countComparator() {
        comparators++;
    }

    public static long comparatorsPostponed() {
        return comparators;
    }

    public static long ticksHeld() {
        return held;
    }

    public static long held() {
        return held + comparators + Structures.postponed();
    }

    public static void resetCounters() {
        held = 0;
        comparators = 0;
        Structures.reset();
        OffThread.reset();
        SameFiles.reset();
        PreWarm.reset();
        ModFixes.reset();
    }
}
