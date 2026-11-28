package com.craisinlord.heimlich.core;

import java.util.List;

public record FreezeRecord(
        int v,
        long timeMillis,
        String side,
        long busyMs,
        Cause cause,
        Confidence confidence,
        int samplesTaken,
        int samplesExpected,
        long cpuMs,
        long gcMs,
        long lateMs,
        MachineState machine,
        ChunkRequest chunk,
        ContextInfo context,
        String lockOwner,
        List<Share> stacks
) {
    public double coverage() {
        return samplesExpected == 0 ? 0 : Math.min(1.0, samplesTaken / (double) samplesExpected);
    }

    public record Share(int count, List<String> frames) {
    }
}
