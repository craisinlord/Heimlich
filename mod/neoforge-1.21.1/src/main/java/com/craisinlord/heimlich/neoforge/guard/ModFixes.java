package com.craisinlord.heimlich.neoforge.guard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

public final class ModFixes {
    private static long skipped;

    private ModFixes() {
    }

    public static boolean on() {
        return Guards.on(Guards.Guard.MOD_FIXES);
    }

    public static boolean away(BlockGetter getter, BlockPos pos) {
        if (!on() || !(getter instanceof Level level)) {
            return false;
        }
        if (!level.isClientSide()) {
            MinecraftServer server = level.getServer();
            if (server == null || !server.isSameThread()) {
                skipped++;
                return true;
            }
        }
        if (level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())) != null) {
            return false;
        }
        skipped++;
        return true;
    }

    public static boolean away(LevelReader level, BlockPos pos) {
        if (!on() || !(level instanceof ServerLevel server) || server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null) {
            return false;
        }
        skipped++;
        return true;
    }

    public static void count() {
        skipped++;
    }

    public static long skipped() {
        return skipped;
    }

    public static void reset() {
        skipped = 0;
    }
}
