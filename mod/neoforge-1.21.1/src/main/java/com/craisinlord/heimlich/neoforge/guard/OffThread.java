package com.craisinlord.heimlich.neoforge.guard;

import com.craisinlord.heimlich.neoforge.mixin.ChunkCacheAccess;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class OffThread {
    private static final long WAIT_NANOS = 50_000_000L;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("heimlich_offthread", Comparator.comparingLong(ChunkPos::toLong));
    private static final AtomicLong HANDED = new AtomicLong();
    private static final AtomicLong HANDED_NANOS = new AtomicLong();
    private static final AtomicLong PRESENT = new AtomicLong();
    private static final AtomicLong FALLBACKS = new AtomicLong();
    private static final AtomicLong POSTED_WAITS = new AtomicLong();
    private static final AtomicLong POSTED_NANOS = new AtomicLong();
    private static final Field PROCESSOR = processorField();

    private OffThread() {
    }

    public static boolean applies() {
        return Guards.on(Guards.Guard.OFF_THREAD) && !(Thread.currentThread() instanceof ForkJoinWorkerThread);
    }

    public static ChunkAccess get(ServerChunkCache cache, int x, int z, ChunkStatus status) {
        long start = System.nanoTime();
        ChunkCacheAccess access = (ChunkCacheAccess) cache;
        ChunkHolder holder = access.heimlich$holder(ChunkPos.asLong(x, z));
        ChunkAccess loaded = holder == null ? null : holder.getChunkIfPresent(status);
        if (loaded != null) {
            PRESENT.incrementAndGet();
            return loaded;
        }
        Executor main = processor(cache);
        if (main == null) {
            FALLBACKS.incrementAndGet();
            return null;
        }
        MinecraftServer server = cache.getLevel().getServer();
        ChunkPos pos = new ChunkPos(x, z);
        int level = ChunkLevel.byStatus(status);
        try {
            CompletableFuture<ChunkResult<ChunkAccess>> future = CompletableFuture.supplyAsync(() -> {
                cache.chunkMap.getDistanceManager().addTicket(TICKET, pos, level, pos);
                return access.heimlich$futureOnMain(x, z, status, true);
            }, main).thenCompose(next -> next).whenComplete((done, error) -> main.execute(
                    () -> cache.chunkMap.getDistanceManager().removeTicket(TICKET, pos, level, pos)));
            ChunkResult<ChunkAccess> result = null;
            while (result == null) {
                if (!server.isRunning()) {
                    FALLBACKS.incrementAndGet();
                    return null;
                }
                try {
                    result = future.get(1, TimeUnit.SECONDS);
                } catch (TimeoutException ignored) {
                }
            }
            ChunkAccess chunk = result.orElse(null);
            if (chunk == null) {
                FALLBACKS.incrementAndGet();
                return null;
            }
            HANDED.incrementAndGet();
            HANDED_NANOS.addAndGet(System.nanoTime() - start);
            return chunk;
        } catch (CompletionException | ExecutionException | IllegalStateException e) {
            FALLBACKS.incrementAndGet();
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            FALLBACKS.incrementAndGet();
            return null;
        }
    }

    private static Executor processor(ServerChunkCache cache) {
        if (PROCESSOR == null) {
            return null;
        }
        try {
            return PROCESSOR.get(cache) instanceof Executor executor ? executor : null;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static Field processorField() {
        try {
            Field field = ServerChunkCache.class.getDeclaredField("mainThreadProcessor");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static void postedRan(long nanos) {
        if (nanos >= WAIT_NANOS) {
            POSTED_WAITS.incrementAndGet();
            POSTED_NANOS.addAndGet(nanos);
        }
    }

    public static long handed() {
        return HANDED.get();
    }

    public static double handedSeconds() {
        return HANDED_NANOS.get() / 1e9;
    }

    public static long present() {
        return PRESENT.get();
    }

    public static long fallbacks() {
        return FALLBACKS.get();
    }

    public static long postedWaits() {
        return POSTED_WAITS.get();
    }

    public static double postedSeconds() {
        return POSTED_NANOS.get() / 1e9;
    }

    static void reset() {
        HANDED.set(0);
        HANDED_NANOS.set(0);
        PRESENT.set(0);
        FALLBACKS.set(0);
        POSTED_WAITS.set(0);
        POSTED_NANOS.set(0);
    }
}
