package com.craisinlord.heimlich.neoforge.guard;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.Comparator;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class BackgroundRequests {
    private static final int LIMIT = 64;
    private static final int TICKS = 100;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("heimlich_request", Comparator.comparingLong(ChunkPos::toLong), TICKS);
    private final ServerLevel level;
    private final ChunkStatus status;
    private final Long2LongOpenHashMap askedUntil = new Long2LongOpenHashMap();

    BackgroundRequests(ServerLevel level, ChunkStatus status) {
        this.level = level;
        this.status = status;
    }

    boolean request(long key, long time) {
        if (askedUntil.get(key) > time) {
            return true;
        }
        if (!askedUntil.containsKey(key) && askedUntil.size() >= LIMIT) {
            askedUntil.values().removeIf(until -> until <= time);
            if (askedUntil.size() >= LIMIT) {
                return false;
            }
        }
        ask(key, time);
        return true;
    }

    void keep(long key, long time) {
        if (askedUntil.containsKey(key) && askedUntil.get(key) <= time) {
            ask(key, time);
        }
    }

    private void ask(long key, long time) {
        askedUntil.put(key, time + TICKS / 2);
        ChunkPos pos = new ChunkPos(key);
        if (status == ChunkStatus.FULL) {
            level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
        } else {
            level.getChunkSource().chunkMap.getDistanceManager().addTicket(TICKET, pos, ChunkLevel.byStatus(status), pos);
        }
    }
}
