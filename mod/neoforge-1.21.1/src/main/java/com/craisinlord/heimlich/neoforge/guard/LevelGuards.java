package com.craisinlord.heimlich.neoforge.guard;

import com.craisinlord.heimlich.neoforge.guard.Guards.Guard;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;

public final class LevelGuards {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int READY_TICKS = 10;
    private static final int PRUNE_TICKS = 200;
    private static final int MAX_HOLD_TICKS = 1200;
    private static final int MAX_ABSENT_TICKS = 40;
    private static final int READY = 0;
    private static final int PENDING = 1;
    private static final int ABSENT = 2;
    private static final int MAX_LEARNED = 4096;
    private static final int MAX_LEARNED_EACH = 4;
    private static final int MAX_LEARNED_DISTANCE = 4;
    private static final int MAX_COMPARATORS = 1024;
    private static final int COMPARATOR_TICKS = 5;

    private final ServerLevel level;
    private final ServerChunkCache chunks;
    private final BackgroundRequests requests;
    private final Ring near = new Ring(1);
    private final Ring far = new Ring(2);
    private final Holds chunkHolds = new Holds(MAX_HOLD_TICKS);
    private final Holds absentHolds = new Holds(MAX_ABSENT_TICKS);
    private final Holds blockHolds = new Holds(MAX_HOLD_TICKS);
    private final Long2ObjectLinkedOpenHashMap<Learned> learned = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Postponed> comparators = new Long2ObjectOpenHashMap<>();
    private boolean replaying;
    private long time = Long.MIN_VALUE;

    public LevelGuards(ServerLevel level) {
        this.level = level;
        this.chunks = level.getChunkSource();
        this.requests = new BackgroundRequests(level, ChunkStatus.FULL);
    }

    public boolean mayTick(BlockEntity blockEntity) {
        if (Thread.currentThread() != level.getServer().getRunningThread()) {
            return true;
        }
        boolean rings = Guards.on(Guard.MACHINES);
        boolean reach = Guards.on(Guard.MACHINE_REACH);
        if (!rings && !reach) {
            return true;
        }
        advance();
        BlockPos pos = blockEntity.getBlockPos();
        int x = pos.getX() >> 4;
        int z = pos.getZ() >> 4;
        if (rings) {
            Ring ring = reach && Guards.reachesFar(blockEntity.getType()) ? far : near;
            long key = ChunkPos.asLong(x, z);
            int state = ring.state(x, z);
            if (!absentHolds.settle(key, state != ABSENT) | !chunkHolds.settle(key, state != PENDING)) {
                Guards.countHeld();
                return false;
            }
        }
        if (reach && !learned.isEmpty()) {
            Learned entry = learned.get(pos.asLong());
            if (entry != null && entry.type != blockEntity.getType()) {
                learned.remove(pos.asLong());
                blockHolds.settle(pos.asLong(), true);
                entry = null;
            }
            if (entry != null && !blockHolds.settle(pos.asLong(), available(entry.needs))) {
                Guards.countHeld();
                return false;
            }
        }
        return true;
    }

    public void learn(BlockEntity blockEntity, int chunkX, int chunkZ) {
        BlockPos pos = blockEntity.getBlockPos();
        int distance = Math.max(Math.abs(chunkX - (pos.getX() >> 4)), Math.abs(chunkZ - (pos.getZ() >> 4)));
        if (distance == 0 || distance > MAX_LEARNED_DISTANCE) {
            return;
        }
        Guards.noteReach(blockEntity.getType(), pos, distance);
        Learned entry = learned.getAndMoveToLast(pos.asLong());
        if (entry == null || entry.type != blockEntity.getType()) {
            entry = new Learned(blockEntity.getType());
            learned.putAndMoveToLast(pos.asLong(), entry);
            if (learned.size() > MAX_LEARNED) {
                learned.removeFirst();
            }
        }
        LongArrayList needs = entry.needs;
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (!needs.contains(key)) {
            if (needs.size() >= MAX_LEARNED_EACH) {
                needs.removeLong(0);
            }
            needs.add(key);
        }
    }

    public boolean pending(BlockPos pos) {
        if (replaying) {
            return false;
        }
        int x = pos.getX() >> 4;
        int z = pos.getZ() >> 4;
        return chunks.getChunkNow(x, z) == null;
    }

    public boolean postponeComparator(BlockPos source, Block block, BlockPos read) {
        if (Guards.on(Guard.NO_REPLAY)) {
            return true;
        }
        long key = source.asLong();
        Postponed entry = comparators.get(key);
        if (entry == null) {
            if (comparators.size() >= MAX_COMPARATORS) {
                return false;
            }
            entry = new Postponed(level.getGameTime());
            comparators.put(key, entry);
        }
        entry.block = block;
        long chunk = ChunkPos.asLong(read.getX() >> 4, read.getZ() >> 4);
        if (!entry.reads.contains(chunk)) {
            entry.reads.add(chunk);
        }
        advance();
        requests.request(chunk, time);
        return true;
    }

    public void tick() {
        if (comparators.isEmpty() || level.getGameTime() % COMPARATOR_TICKS != 0) {
            return;
        }
        long now = level.getGameTime();
        LongArrayList due = new LongArrayList();
        LongArrayList overdue = new LongArrayList();
        ObjectIterator<Long2ObjectMap.Entry<Postponed>> entries = comparators.long2ObjectEntrySet().fastIterator();
        while (entries.hasNext()) {
            Long2ObjectMap.Entry<Postponed> next = entries.next();
            long key = next.getLongKey();
            Postponed entry = next.getValue();
            int x = BlockPos.getX(key) >> 4;
            int z = BlockPos.getZ(key) >> 4;
            if (!chunks.hasChunk(x, z)) {
                entries.remove();
            } else if (chunks.getChunkNow(x, z) == null) {
                continue;
            } else if (now - entry.since >= MAX_HOLD_TICKS) {
                overdue.add(key);
            } else if (readsLoaded(entry.reads, now)) {
                due.add(key);
            }
        }
        for (int i = 0; i < due.size(); i++) {
            replay(due.getLong(i));
        }
        replaying = true;
        try {
            for (int i = 0; i < overdue.size(); i++) {
                try {
                    replay(overdue.getLong(i));
                } catch (IllegalStateException e) {
                    comparators.remove(overdue.getLong(i));
                    LOGGER.warn("Dropped a comparator update at {} after 60 s: {}", BlockPos.of(overdue.getLong(i)), e.toString());
                }
            }
        } finally {
            replaying = false;
        }
    }

    private boolean readsLoaded(LongArrayList reads, long now) {
        boolean all = true;
        for (int i = 0; i < reads.size(); i++) {
            long chunk = reads.getLong(i);
            if (chunks.getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) == null) {
                requests.request(chunk, now);
                all = false;
            }
        }
        return all;
    }

    private void replay(long key) {
        Postponed entry = comparators.remove(key);
        if (entry != null) {
            level.updateNeighbourForOutputSignal(BlockPos.of(key), entry.block);
            Postponed again = comparators.get(key);
            if (again != null) {
                again.since = entry.since;
            }
        }
    }

    private boolean available(LongArrayList needs) {
        boolean all = true;
        for (int i = 0; i < needs.size(); i++) {
            long key = needs.getLong(i);
            if (chunks.getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) != null) {
                requests.keep(key, time);
            } else if (requests.request(key, time)) {
                all = false;
            }
        }
        return all;
    }

    private void advance() {
        long now = level.getGameTime();
        if (now != time) {
            time = now;
            near.waiting.clear();
            far.waiting.clear();
            if (now % PRUNE_TICKS == 0) {
                near.readyUntil.values().removeIf(until -> until < now);
                far.readyUntil.values().removeIf(until -> until < now);
                chunkHolds.prune();
                absentHolds.prune();
                blockHolds.prune();
            }
        }
    }

    private static final class Postponed {
        private Block block;
        private long since;
        private final LongArrayList reads = new LongArrayList(1);

        private Postponed(long since) {
            this.since = since;
        }
    }

    private static final class Learned {
        private final BlockEntityType<?> type;
        private final LongArrayList needs = new LongArrayList(1);

        private Learned(BlockEntityType<?> type) {
            this.type = type;
        }
    }

    private final class Holds {
        private final Long2LongOpenHashMap since = new Long2LongOpenHashMap();
        private final Long2LongOpenHashMap seen = new Long2LongOpenHashMap();

        private final int limit;

        private Holds(int limit) {
            this.limit = limit;
            since.defaultReturnValue(Long.MIN_VALUE);
        }

        private boolean settle(long key, boolean settled) {
            if (settled) {
                if (!since.isEmpty()) {
                    since.remove(key);
                    seen.remove(key);
                }
                return true;
            }
            long began = since.get(key);
            if (began == Long.MIN_VALUE) {
                since.put(key, time);
                began = time;
            }
            seen.put(key, time);
            return time - began >= limit;
        }

        private void prune() {
            seen.long2LongEntrySet().removeIf(entry -> {
                boolean old = entry.getLongValue() < time - PRUNE_TICKS;
                if (old) {
                    since.remove(entry.getLongKey());
                }
                return old;
            });
        }
    }

    private final class Ring {
        private final int radius;
        private final Long2LongOpenHashMap readyUntil = new Long2LongOpenHashMap();
        private final Long2IntOpenHashMap waiting = new Long2IntOpenHashMap();

        private Ring(int radius) {
            this.radius = radius;
            readyUntil.defaultReturnValue(Long.MIN_VALUE);
        }

        private int state(int x, int z) {
            long key = ChunkPos.asLong(x, z);
            if (readyUntil.get(key) >= time) {
                return READY;
            }
            int known = waiting.get(key);
            if (known != READY) {
                return known;
            }
            int state = stateNow(x, z);
            if (state == READY) {
                readyUntil.put(key, time + READY_TICKS);
            } else {
                waiting.put(key, state);
            }
            return state;
        }

        private int stateNow(int x, int z) {
            int state = READY;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if ((dx != 0 || dz != 0) && chunks.getChunkNow(x + dx, z + dz) == null) {
                        if (chunks.hasChunk(x + dx, z + dz)) {
                            return PENDING;
                        }
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == 1 && !Guards.on(Guard.LOOSE)) {
                            state = ABSENT;
                        }
                    }
                }
            }
            return state;
        }
    }
}
