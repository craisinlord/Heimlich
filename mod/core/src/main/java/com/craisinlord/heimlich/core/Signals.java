package com.craisinlord.heimlich.core;

import com.sun.management.GarbageCollectionNotificationInfo;
import com.sun.management.GcInfo;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.management.ListenerNotFoundException;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;

public final class Signals {
    private static final int KEEP = 512;
    private final ArrayDeque<long[]> pauses = new ArrayDeque<>();
    private final List<NotificationEmitter> emitters = new ArrayList<>();
    private final NotificationListener listener = (notification, handback) -> {
        if (notification.getType().equals(GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION)) {
            record(GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData()).getGcInfo());
        }
    };
    private volatile long heapAfterGc = -1;

    public void start() {
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            String name = bean.getName();
            if (name.contains("Concurrent") || name.contains("Cycles") || !(bean instanceof NotificationEmitter emitter)) {
                continue;
            }
            emitter.addNotificationListener(listener, null, null);
            emitters.add(emitter);
        }
    }

    public void stop() {
        for (NotificationEmitter emitter : emitters) {
            try {
                emitter.removeNotificationListener(listener);
            } catch (ListenerNotFoundException ignored) {
                continue;
            }
        }
        emitters.clear();
    }

    private void record(GcInfo info) {
        long base = System.nanoTime() - ManagementFactory.getRuntimeMXBean().getUptime() * 1_000_000L;
        long from = base + info.getStartTime() * 1_000_000L;
        long to = from + info.getDuration() * 1_000_000L;
        long used = 0;
        for (Map.Entry<String, MemoryUsage> entry : info.getMemoryUsageAfterGc().entrySet()) {
            if (!entry.getKey().contains("Metaspace") && !entry.getKey().contains("Code") && !entry.getKey().contains("Class")) {
                used += entry.getValue().getUsed();
            }
        }
        heapAfterGc = used;
        synchronized (pauses) {
            pauses.addLast(new long[]{from, to});
            while (pauses.size() > KEEP) {
                pauses.removeFirst();
            }
        }
    }

    public long gcNanosBetween(long from, long to) {
        long total = 0;
        synchronized (pauses) {
            for (long[] pause : pauses) {
                total += Math.max(0, Math.min(to, pause[1]) - Math.max(from, pause[0]));
            }
        }
        return total;
    }

    public MachineState machine() {
        Runtime runtime = Runtime.getRuntime();
        long free = -1;
        long total = -1;
        double system = -1;
        double process = -1;
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean) {
            free = bean.getFreeMemorySize();
            total = bean.getTotalMemorySize();
            system = bean.getCpuLoad();
            process = bean.getProcessCpuLoad();
        }
        return new MachineState(heapAfterGc, runtime.maxMemory(), free, total, system, process, runtime.availableProcessors());
    }
}
