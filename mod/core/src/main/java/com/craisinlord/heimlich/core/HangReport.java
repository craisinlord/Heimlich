package com.craisinlord.heimlich.core;

import java.lang.management.LockInfo;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.List;

final class HangReport {
    private static final int FRAMES = 60;

    private HangReport() {
    }

    static String write(WatchedThread watched, long elapsedMs, List<Sample> samples, ThreadMXBean threads) {
        StringBuilder out = new StringBuilder();
        out.append("The ").append(watched.side()).append(" thread has not finished its work for ").append(elapsedMs / 1000).append(" s\n");
        ChunkRequest chunk = watched.chunkRequest();
        if (chunk != null) {
            out.append("Last chunk asked for: ").append(chunk.x()).append(", ").append(chunk.z())
                    .append(" in ").append(chunk.dimension()).append(" (").append(chunk.status()).append(")\n");
        }
        if (!samples.isEmpty()) {
            for (ContextInfo info : samples.get(samples.size() - 1).contexts()) {
                out.append("Inside: ").append(info.kind()).append(' ').append(info.id());
                if (info.position() != null) {
                    out.append(" at ").append(info.position());
                }
                out.append('\n');
            }
        }
        long[] deadlocked = threads.findDeadlockedThreads();
        ThreadInfo[] all = threads.dumpAllThreads(threads.isObjectMonitorUsageSupported(), threads.isSynchronizerUsageSupported());
        if (deadlocked != null) {
            out.append("Deadlock:");
            Arrays.stream(all).filter(i -> Arrays.stream(deadlocked).anyMatch(id -> id == i.getThreadId()))
                    .forEach(i -> out.append(" [").append(i.getThreadName()).append(']'));
            out.append('\n');
        }
        Thread main = watched.thread();
        long mainId = main == null ? -1 : main.getId();
        Arrays.stream(all).filter(i -> i.getThreadId() == mainId).forEach(i -> append(out, i));
        Arrays.stream(all).filter(i -> i.getThreadId() != mainId).forEach(i -> append(out, i));
        return out.toString();
    }

    private static void append(StringBuilder out, ThreadInfo info) {
        out.append("\n\"").append(info.getThreadName()).append("\" ").append(info.getThreadState());
        LockInfo lock = info.getLockInfo();
        if (lock != null) {
            out.append(" on ").append(lock.getClassName());
        }
        if (info.getLockOwnerName() != null) {
            out.append(" held by \"").append(info.getLockOwnerName()).append('"');
        }
        out.append('\n');
        StackTraceElement[] frames = info.getStackTrace();
        for (int i = 0; i < Math.min(FRAMES, frames.length); i++) {
            out.append("    ").append(frames[i]).append('\n');
        }
    }
}
