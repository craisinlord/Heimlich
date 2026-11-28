package com.craisinlord.heimlich.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class Verdicts {
    private static final int KEPT_STACKS = 5;
    private static final int KEPT_FRAMES = 60;
    private static final long PAUSE_FLOOR_MS = 400;
    private static final Set<String> FILE_CLASSES = Set.of(
            "java.io.RandomAccessFile", "java.io.FileInputStream", "java.io.FileOutputStream", "java.io.FileDescriptor",
            "sun.nio.ch.FileDispatcherImpl", "sun.nio.ch.UnixFileDispatcherImpl", "sun.nio.ch.WindowsFileDispatcherImpl",
            "sun.nio.fs.WindowsNativeDispatcher", "sun.nio.fs.UnixNativeDispatcher");
    private static final Set<String> NET_CLASSES = Set.of(
            "sun.nio.ch.Net", "sun.nio.ch.SocketDispatcher", "java.net.Inet4AddressImpl", "java.net.Inet6AddressImpl");

    private final Set<String> chunkWaitClasses;

    public Verdicts(Set<String> chunkWaitClasses) {
        this.chunkWaitClasses = chunkWaitClasses;
    }

    public FreezeRecord judge(Stretch stretch, List<Sample> samples, long lateNanos, long gcNanos, MachineState machine) {
        long busyMs = stretch.busyNanos() / 1_000_000L;
        long cpuMs = stretch.cpuNanos() / 1_000_000L;
        long gcMs = gcNanos / 1_000_000L;
        long lateMs = lateNanos / 1_000_000L;
        int expected = Watcher.expectedSamples(busyMs);
        double coverage = expected == 0 ? 0 : Math.min(1.0, samples.size() / (double) expected);
        Cause cause = cause(busyMs, cpuMs, gcMs, lateMs, expected, coverage, samples);
        return new FreezeRecord(1, System.currentTimeMillis(), stretch.side(), busyMs, cause,
                confidence(cause, busyMs, gcMs, coverage, samples), samples.size(), expected, cpuMs, gcMs, lateMs, machine,
                cause == Cause.CHUNK_WAIT ? stretch.chunkRequest() : null, context(samples), owner(samples), stacks(samples));
    }

    private Cause cause(long busyMs, long cpuMs, long gcMs, long lateMs, int expected, double coverage, List<Sample> samples) {
        if (lateMs > 20_000 && cpuMs < busyMs / 100) {
            return Cause.OUTSIDE_PAUSE;
        }
        if (gcMs * 2 >= busyMs) {
            return Cause.MEMORY_CLEANING;
        }
        double io = share(samples, s -> touches(s, FILE_CLASSES) || touches(s, NET_CLASSES));
        if (busyMs >= PAUSE_FLOOR_MS && expected >= 4) {
            boolean missing = cpuMs * 5 < busyMs * 3 && (coverage < 0.4 || lateMs * 5 >= busyMs * 2);
            double runnable = share(samples, s -> s.state() == Thread.State.RUNNABLE && !waitsForChunk(s));
            boolean starved = cpuMs * 5 < busyMs * 2 && runnable >= 0.5 && io < 0.2;
            if (missing || starved) {
                return Cause.MACHINE_BUSY;
            }
        }
        if (samples.isEmpty()) {
            return Cause.UNKNOWN;
        }
        if (share(samples, this::waitsForChunk) >= 0.5) {
            return Cause.CHUNK_WAIT;
        }
        if (share(samples, this::waitsForLock) >= 0.5) {
            return Cause.LOCK;
        }
        if (io >= 0.5 && share(samples, s -> inside(s, ContextKind.SAVE)) < 0.5) {
            return Cause.NETWORK_OR_DISK;
        }
        if (share(samples, this::loadsClasses) >= 0.3) {
            return Cause.FIRST_USE;
        }
        if (share(samples, s -> inside(s, ContextKind.SAVE)) >= 0.5) {
            return Cause.SAVING;
        }
        if (share(samples, s -> inside(s, ContextKind.SEARCH)) >= 0.5) {
            return Cause.SEARCHING;
        }
        if (share(samples, s -> inside(s, ContextKind.LOADING)) >= 0.5) {
            return Cause.LOADING;
        }
        return Cause.WORK;
    }

    private static Confidence confidence(Cause cause, long busyMs, long gcMs, double coverage, List<Sample> samples) {
        if (cause == Cause.MEMORY_CLEANING) {
            return gcMs * 10 >= busyMs * 7 ? Confidence.VERY_LIKELY : Confidence.PROBABLY;
        }
        if (cause == Cause.UNKNOWN) {
            return Confidence.NOT_SURE;
        }
        if (cause == Cause.MACHINE_BUSY || cause == Cause.OUTSIDE_PAUSE) {
            return Confidence.PROBABLY;
        }
        if (samples.size() >= 8 && coverage >= 0.6) {
            return Confidence.VERY_LIKELY;
        }
        return samples.size() >= 3 ? Confidence.PROBABLY : Confidence.NOT_SURE;
    }

    private boolean waitsForChunk(Sample sample) {
        if (sample.contexts().stream().anyMatch(c -> c.kind() == ContextKind.CHUNK_WAIT)) {
            return true;
        }
        int limit = Math.min(14, sample.frames().length);
        boolean parked = limit > 0 && (sample.frames()[0].getMethodName().startsWith("park") || sample.frames()[0].getMethodName().startsWith("yield"));
        for (int i = 0; parked && i < limit; i++) {
            if (chunkWaitClasses.contains(sample.frames()[i].getClassName())) {
                return true;
            }
        }
        return false;
    }

    private boolean waitsForLock(Sample sample) {
        if (sample.state() == Thread.State.BLOCKED) {
            return true;
        }
        if (sample.state() == Thread.State.RUNNABLE) {
            return false;
        }
        int limit = Math.min(8, sample.frames().length);
        for (int i = 0; i < limit; i++) {
            String name = sample.frames()[i].getClassName();
            if (name.startsWith("java.util.concurrent.locks.") && !name.endsWith("LockSupport")) {
                return true;
            }
        }
        return false;
    }

    private boolean loadsClasses(Sample sample) {
        int limit = Math.min(60, sample.frames().length);
        for (int i = 0; i < limit; i++) {
            StackTraceElement frame = sample.frames()[i];
            String name = frame.getClassName();
            if (name.equals("java.lang.ClassLoader") || name.equals("cpw.mods.cl.ModuleClassLoader")
                    || name.startsWith("org.spongepowered.asm.mixin.transformer.")
                    || name.startsWith("net.fabricmc.loader.impl.launch.knot.KnotClass")) {
                return true;
            }
        }
        return false;
    }

    private static boolean touches(Sample sample, Set<String> classes) {
        int limit = Math.min(6, sample.frames().length);
        for (int i = 0; i < limit; i++) {
            if (classes.contains(sample.frames()[i].getClassName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean inside(Sample sample, ContextKind kind) {
        return sample.contexts().stream().anyMatch(c -> c.kind() == kind);
    }

    private static double share(List<Sample> samples, Predicate<Sample> test) {
        return samples.isEmpty() ? 0 : samples.stream().filter(test).count() / (double) samples.size();
    }

    private static ContextInfo context(List<Sample> samples) {
        Map<ContextInfo, Integer> counts = new LinkedHashMap<>();
        for (Sample sample : samples) {
            for (int i = sample.contexts().size() - 1; i >= 0; i--) {
                ContextInfo info = sample.contexts().get(i);
                if (info.kind() != ContextKind.CHUNK_WAIT) {
                    counts.merge(info, 1, Integer::sum);
                    break;
                }
            }
        }
        return counts.entrySet().stream().filter(e -> e.getValue() * 10 >= samples.size() * 4)
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    private static String owner(List<Sample> samples) {
        return samples.stream().map(Sample::lockOwner).filter(o -> o != null).findFirst().orElse(null);
    }

    private static List<FreezeRecord.Share> stacks(List<Sample> samples) {
        Map<List<String>, Integer> counts = new LinkedHashMap<>();
        for (Sample sample : samples) {
            List<String> frames = new ArrayList<>();
            Arrays.stream(sample.frames()).limit(KEPT_FRAMES).forEach(f -> frames.add(f.getClassName() + "." + f.getMethodName()));
            counts.merge(frames, 1, Integer::sum);
        }
        return counts.entrySet().stream().sorted(Map.Entry.<List<String>, Integer>comparingByValue().reversed())
                .limit(KEPT_STACKS).map(e -> new FreezeRecord.Share(e.getValue(), e.getKey())).toList();
    }
}
