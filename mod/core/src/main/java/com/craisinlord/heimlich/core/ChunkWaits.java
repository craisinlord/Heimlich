package com.craisinlord.heimlich.core;

import java.util.List;
import java.util.function.Consumer;

public final class ChunkWaits {
    private static final int TRACES_PER_MINUTE = 20;
    private final WatchedThread thread;
    private final long traceNanos;
    private volatile Consumer<ChunkWait> listener = wait -> {
    };
    private int depth;
    private long begin;
    private long minuteStart = System.nanoTime();
    private int tracesThisMinute;
    private long count;
    private long total;
    private long worst;

    public ChunkWaits(WatchedThread thread, long traceMillis) {
        this.thread = thread;
        this.traceNanos = traceMillis * 1_000_000L;
    }

    public void listen(Consumer<ChunkWait> next) {
        listener = next;
    }

    public boolean enter() {
        if (Thread.currentThread() != thread.thread()) {
            return false;
        }
        if (depth++ == 0) {
            begin = System.nanoTime();
        }
        return true;
    }

    public void exit(boolean entered) {
        if (!entered || --depth != 0) {
            return;
        }
        long took = System.nanoTime() - begin;
        if (took < traceNanos) {
            return;
        }
        count++;
        total += took;
        worst = Math.max(worst, took);
        listener.accept(new ChunkWait(took, thread.chunkRequest(), thread.innermost(ContextKind.BLOCK_ENTITY, ContextKind.ENTITY), trace()));
    }

    private List<StackWalker.StackFrame> trace() {
        long now = System.nanoTime();
        if (now - minuteStart > 60_000_000_000L) {
            minuteStart = now;
            tracesThisMinute = 0;
        }
        if (tracesThisMinute++ >= TRACES_PER_MINUTE) {
            return List.of();
        }
        return StackWalker.getInstance().walk(frames -> frames.skip(2).limit(60).toList());
    }

    public Totals totals() {
        return new Totals(count, total / 1_000_000L, worst / 1_000_000L);
    }

    public void reset() {
        count = 0;
        total = 0;
        worst = 0;
    }

    public record Totals(long count, long totalMs, long worstMs) {
    }
}
