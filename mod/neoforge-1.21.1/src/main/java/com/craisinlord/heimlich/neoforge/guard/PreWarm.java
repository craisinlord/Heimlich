package com.craisinlord.heimlich.neoforge.guard;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.dimension.DimensionType;

public final class PreWarm {
    private static final int TICKS = 600;
    private static final int PORTAL_RADIUS = 2;
    private static final int PORTAL_AGAIN = 300;
    private static final int MIN_PORTAL_WAIT = 20;
    private static final int REMEMBERED = 256;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("heimlich_prewarm", Comparator.comparingLong(ChunkPos::toLong), TICKS);
    private static final Map<UUID, Long> PORTAL_WARMED = new HashMap<>();
    private static long portals;

    private PreWarm() {
    }

    public static void portal(ServerPlayer player) {
        PortalProcessor process = player.portalProcess;
        if (process == null || !process.isInsidePortalThisTick() || !(Blocks.NETHER_PORTAL instanceof Portal portal)
                || !process.isSamePortal(portal) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getServer().getTickCount();
        Long last = PORTAL_WARMED.get(player.getUUID());
        if (last != null && now - last < PORTAL_AGAIN) {
            return;
        }
        if (portal.getPortalTransitionTime(level, player) < MIN_PORTAL_WAIT) {
            return;
        }
        ResourceKey<Level> key = level.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER;
        ServerLevel destination = level.getServer().getLevel(key);
        if (destination == null || !level.getServer().isLevelEnabled(destination)) {
            return;
        }
        if (PORTAL_WARMED.size() >= REMEMBERED) {
            PORTAL_WARMED.values().removeIf(time -> now - time >= PORTAL_AGAIN);
        }
        PORTAL_WARMED.put(player.getUUID(), now);
        double scale = DimensionType.getTeleportationScale(level.dimensionType(), destination.dimensionType());
        BlockPos target = destination.getWorldBorder().clampToBounds(player.getX() * scale, player.getY(), player.getZ() * scale);
        warm(destination, target, PORTAL_RADIUS);
        portals++;
    }

    private static void warm(ServerLevel level, BlockPos centre, int radius) {
        ChunkPos middle = new ChunkPos(centre);
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                ChunkPos pos = new ChunkPos(middle.x + x, middle.z + z);
                level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
            }
        }
    }

    public static long portals() {
        return portals;
    }

    public static void forget() {
        PORTAL_WARMED.clear();
    }

    static void reset() {
        portals = 0;
    }
}
