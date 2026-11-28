package com.craisinlord.heimlich.core;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class WatchedThread {
    private static final int MAX_DEPTH = 32;
    private static final long MAX_IDLE_WAIT = 100_000_000L;
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    private static final boolean CPU_TIME = THREADS.isCurrentThreadCpuTimeSupported();

    private final String side;
    private final long freezeNanos;
    private final ConcurrentLinkedQueue<Stretch> completed = new ConcurrentLinkedQueue<>();
    private final ContextKind[] kinds = new ContextKind[MAX_DEPTH];
    private final Object[] values = new Object[MAX_DEPTH];
    private volatile Thread thread;
    private volatile long start;
    private volatile long idle;
    private volatile long idleSince;
    private volatile int sequence;
    private volatile int depth;
    private volatile ChunkRequest chunkRequest;
    private long cpuStart;

    public WatchedThread(String side, long freezeMillis) {
        this.side = side;
        this.freezeNanos = freezeMillis * 1_000_000L;
    }

    public void beginStretch() {
        long now = System.nanoTime();
        finish(now);
        Thread current = Thread.currentThread();
        if (thread != current) {
            thread = current;
        }
        if (depth != 0) {
            Arrays.fill(values, null);
            depth = 0;
        }
        chunkRequest = null;
        cpuStart = cpu();
        idle = 0;
        idleSince = 0;
        sequence++;
        start = now;
    }

    public void stop() {
        finish(System.nanoTime());
        start = 0;
        Arrays.fill(values, null);
        depth = 0;
        chunkRequest = null;
        thread = null;
    }

    public void idleBegin() {
        if (start != 0 && Thread.currentThread() == thread) {
            idleSince = System.nanoTime();
        }
    }

    public void idleEnd() {
        long since = idleSince;
        if (since != 0 && Thread.currentThread() == thread) {
            idle += Math.min(MAX_IDLE_WAIT, System.nanoTime() - since);
            idleSince = 0;
        }
    }

    public boolean push(ContextKind kind, Object value) {
        if (Thread.currentThread() != thread) {
            return false;
        }
        int at = depth;
        if (at < MAX_DEPTH) {
            kinds[at] = kind;
            values[at] = value;
        }
        depth = at + 1;
        return true;
    }

    public void pop(boolean pushed) {
        if (!pushed) {
            return;
        }
        int at = depth - 1;
        if (at < 0) {
            return;
        }
        if (at < MAX_DEPTH) {
            values[at] = null;
        }
        depth = at;
    }

    public void requestChunk(ChunkRequest request) {
        if (Thread.currentThread() == thread) {
            chunkRequest = request;
        }
    }

    public String side() {
        return side;
    }

    public Thread thread() {
        return thread;
    }

    public int sequence() {
        return sequence;
    }

    public long overdueNanos(long now) {
        long began = start;
        if (began == 0) {
            return 0;
        }
        long waited = idle;
        long since = idleSince;
        if (since != 0) {
            waited += Math.min(MAX_IDLE_WAIT, Math.max(0, now - since));
        }
        return now - began - waited;
    }

    public long stretchStart() {
        return start;
    }

    ContextFrame[] contexts() {
        int size = Math.min(depth, MAX_DEPTH);
        ContextFrame[] out = new ContextFrame[size];
        for (int i = 0; i < size; i++) {
            out[i] = new ContextFrame(kinds[i], values[i]);
        }
        return out;
    }

    ChunkRequest chunkRequest() {
        return chunkRequest;
    }

    Object innermost(ContextKind first, ContextKind second) {
        for (int i = Math.min(depth, MAX_DEPTH) - 1; i >= 0; i--) {
            if (kinds[i] == first || kinds[i] == second) {
                return values[i];
            }
        }
        return null;
    }

    Stretch pollCompleted() {
        return completed.poll();
    }

    private void finish(long now) {
        long began = start;
        if (began == 0) {
            return;
        }
        long busy = now - began - idle;
        if (busy >= freezeNanos) {
            completed.add(new Stretch(side, sequence, began, now, busy, Math.max(0, cpu() - cpuStart), chunkRequest));
        }
    }

    private static long cpu() {
        return CPU_TIME ? THREADS.getCurrentThreadCpuTime() : 0;
    }

    record ContextFrame(ContextKind kind, Object value) {
    }
}
