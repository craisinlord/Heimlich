package com.craisinlord.heimlich.core;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class Watcher {
    static final long WAKE_MS = 25;
    static final long SAMPLE_AFTER_MS = 150;
    static final long LATE_MS = 30;
    static final long SETTLE_MS = 120;
    static final int MAX_SAMPLES = 256;
    private static final long[] HANG_MS = {10_000, 60_000};

    private final Signals signals;
    private final Verdicts verdicts;
    private final ContextDescriber describer;
    private final FreezeListener listener;
    private final List<WatchedThread> watched = new CopyOnWriteArrayList<>();
    private final Map<WatchedThread, Run> runs = new ConcurrentHashMap<>();
    private final List<Pending> pending = new ArrayList<>();
    private final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
    private volatile Thread worker;
    private volatile ThreadPoolExecutor writer;

    public Watcher(Signals signals, Verdicts verdicts, ContextDescriber describer, FreezeListener listener) {
        this.signals = signals;
        this.verdicts = verdicts;
        this.describer = describer;
        this.listener = listener;
    }

    public void watch(WatchedThread thread) {
        if (!watched.contains(thread)) {
            watched.add(thread);
        }
    }

    public void unwatch(WatchedThread thread) {
        watched.remove(thread);
        runs.remove(thread);
    }

    public synchronized void start() {
        if (worker != null) {
            return;
        }
        signals.start();
        writer = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(256), task -> {
            Thread thread = new Thread(task, "Heimlich Writer");
            thread.setDaemon(true);
            return thread;
        }, new ThreadPoolExecutor.DiscardPolicy());
        Thread thread = new Thread(this::loop, "Heimlich Watcher");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        worker = thread;
        thread.start();
    }

    public synchronized void stop() {
        Thread thread = worker;
        worker = null;
        if (thread != null) {
            thread.interrupt();
            signals.stop();
            writer.shutdown();
            try {
                writer.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void deliver(Runnable task) {
        writer.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                System.err.println("[Heimlich] listener failed: " + e);
            }
        });
    }

    private void loop() {
        long expectedWake = System.nanoTime() + WAKE_MS * 1_000_000L;
        while (worker == Thread.currentThread()) {
            try {
                Thread.sleep(WAKE_MS);
            } catch (InterruptedException e) {
                return;
            }
            long now = System.nanoTime();
            long late = now - expectedWake;
            for (WatchedThread thread : watched) {
                try {
                    inspect(thread, now, late);
                } catch (RuntimeException e) {
                    runs.remove(thread);
                }
            }
            settle(System.nanoTime());
            expectedWake = System.nanoTime() + WAKE_MS * 1_000_000L;
        }
    }

    private void inspect(WatchedThread thread, long now, long late) {
        int sequence = thread.sequence();
        Run run = runs.get(thread);
        drain(thread, run, now, late);
        if (run != null && run.sequence != sequence) {
            runs.remove(thread);
            run = null;
        }
        long overdue = thread.overdueNanos(now);
        if (overdue < SAMPLE_AFTER_MS * 1_000_000L) {
            return;
        }
        if (run == null) {
            run = new Run(sequence);
            runs.put(thread, run);
        }
        if (late >= LATE_MS * 1_000_000L) {
            run.lateNanos += Math.min(late, overdue);
        }
        long elapsed = overdue / 1_000_000L;
        if (run.samples.size() < MAX_SAMPLES && now - run.lastSample >= intervalMs(elapsed) * 1_000_000L - 2_000_000L) {
            sample(thread, run, now);
        }
        if (run.hangs < HANG_MS.length && elapsed >= HANG_MS[run.hangs]) {
            run.hangs++;
            String report = HangReport.write(thread, elapsed, run.samples, threads);
            String side = thread.side();
            deliver(() -> listener.onHang(side, elapsed, report));
        }
    }

    private void drain(WatchedThread thread, Run finished, long now, long late) {
        Stretch stretch;
        while ((stretch = thread.pollCompleted()) != null) {
            Run match = finished != null && finished.sequence == stretch.sequence() ? finished : new Run(stretch.sequence());
            if (late >= LATE_MS * 1_000_000L) {
                match.lateNanos += Math.min(late, stretch.busyNanos());
            }
            pending.add(new Pending(stretch, match, now));
        }
    }

    private void sample(WatchedThread watchedThread, Run run, long now) {
        Thread thread = watchedThread.thread();
        if (thread == null) {
            return;
        }
        Thread.State state = thread.getState();
        StackTraceElement[] frames = thread.getStackTrace();
        List<ContextInfo> contexts = describe(watchedThread.contexts());
        String owner = null;
        if (state == Thread.State.BLOCKED) {
            ThreadInfo info = threads.getThreadInfo(thread.getId());
            owner = info == null ? null : info.getLockOwnerName();
        }
        if (watchedThread.sequence() != run.sequence || frames.length == 0) {
            return;
        }
        run.lastSample = now;
        run.samples.add(new Sample(now, state, frames, contexts, owner));
    }

    private List<ContextInfo> describe(WatchedThread.ContextFrame[] frames) {
        List<ContextInfo> out = new ArrayList<>(frames.length);
        for (WatchedThread.ContextFrame frame : frames) {
            if (frame.kind() == null || frame.value() == null) {
                continue;
            }
            try {
                ContextInfo info = describer.describe(frame.kind(), frame.value());
                if (info != null) {
                    out.add(info);
                }
            } catch (RuntimeException e) {
                out.add(new ContextInfo(frame.kind(), "unknown", null));
            }
        }
        return out;
    }

    private void settle(long now) {
        for (int i = pending.size() - 1; i >= 0; i--) {
            Pending entry = pending.get(i);
            if (now - entry.at < SETTLE_MS * 1_000_000L) {
                continue;
            }
            pending.remove(i);
            Stretch stretch = entry.stretch;
            long gc = signals.gcNanosBetween(stretch.startNanos(), stretch.endNanos());
            FreezeRecord record = verdicts.judge(stretch, entry.run.samples, entry.run.lateNanos, gc, signals.machine());
            deliver(() -> listener.onFreeze(record));
        }
    }

    static long intervalMs(long elapsedMs) {
        if (elapsedMs < 2_000) {
            return WAKE_MS;
        }
        return elapsedMs < 10_000 ? 100 : 1_000;
    }

    static int expectedSamples(long busyMs) {
        double at = SAMPLE_AFTER_MS + WAKE_MS / 2.0;
        int count = 0;
        while (at < busyMs && count < MAX_SAMPLES) {
            count++;
            at += intervalMs((long) at);
        }
        return count;
    }

    private static final class Run {
        private final int sequence;
        private final List<Sample> samples = new ArrayList<>();
        private long lateNanos;
        private long lastSample = Long.MIN_VALUE / 2;
        private int hangs;

        private Run(int sequence) {
            this.sequence = sequence;
        }
    }

    private record Pending(Stretch stretch, Run run, long at) {
    }
}
