package com.craisinlord.heimlich.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VerdictsTest {
    private static final MachineState MACHINE = new MachineState(0, 0, 0, 0, 0, 0, 8);
    private final Verdicts verdicts = new Verdicts(Set.of("net.minecraft.server.level.ServerChunkCache"));

    private Cause judge(long busy, long cpu, long late, long gc, int samples, Thread.State state, String... classes) {
        StackTraceElement[] frames = new StackTraceElement[classes.length];
        for (int i = 0; i < classes.length; i++) {
            int dot = classes[i].lastIndexOf('#');
            frames[i] = new StackTraceElement(classes[i].substring(0, dot), classes[i].substring(dot + 1), null, 1);
        }
        List<Sample> list = new ArrayList<>();
        for (int i = 0; i < samples; i++) {
            list.add(new Sample(0, state, frames, List.of(), null));
        }
        Stretch stretch = new Stretch("server", 1, 0, busy * 1_000_000, busy * 1_000_000, cpu * 1_000_000, null);
        return verdicts.judge(stretch, list, late * 1_000_000, gc * 1_000_000, MACHINE).cause();
    }

    @Test
    void pausesWinOverStacks() {
        assertEquals(Cause.MEMORY_CLEANING, judge(1000, 20, 800, 800, 2, Thread.State.RUNNABLE, "com.example.Mod#tick"));
        assertEquals(Cause.MACHINE_BUSY, judge(1800, 100, 1500, 0, 4, Thread.State.RUNNABLE, "com.example.Mod#tick"));
        assertEquals(Cause.MACHINE_BUSY, judge(2000, 78, 0, 0, 60, Thread.State.RUNNABLE, "com.example.Mod#tick"));
        assertEquals(Cause.OUTSIDE_PAUSE, judge(60_000, 10, 59_000, 0, 1, Thread.State.RUNNABLE, "com.example.Mod#tick"));
    }

    @Test
    void parkedInChunkCacheIsAChunkWait() {
        assertEquals(Cause.CHUNK_WAIT, judge(2600, 100, 0, 0, 80, Thread.State.TIMED_WAITING,
                "jdk.internal.misc.Unsafe#park", "net.minecraft.util.thread.BlockableEventLoop#waitForTasks",
                "net.minecraft.server.level.ServerChunkCache#getChunk", "com.example.Mod#tick"));
    }

    @Test
    void yieldingWhileWaitingIsStillAChunkWait() {
        assertEquals(Cause.CHUNK_WAIT, judge(921, 0, 158, 0, 20, Thread.State.RUNNABLE,
                "java.lang.Thread#yield0", "java.lang.Thread#yield", "net.minecraft.util.thread.BlockableEventLoop#waitForTasks",
                "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor#managedBlock", "net.minecraft.server.level.ServerChunkCache#getChunk"));
    }

    @Test
    void aLateWatcherAloneIsNotAPause() {
        assertEquals(Cause.WORK, judge(816, 609, 385, 0, 10, Thread.State.RUNNABLE, "com.example.Mod#tick"));
    }

    @Test
    void shortGcIsStillSeen() {
        assertEquals(Cause.MEMORY_CLEANING, judge(300, 10, 250, 290, 0, Thread.State.RUNNABLE, "x#y"));
    }

    @Test
    void classLoading() {
        assertEquals(Cause.FIRST_USE, judge(1000, 950, 0, 0, 34, Thread.State.RUNNABLE,
                "java.lang.ClassLoader#defineClass1", "com.example.Mod#first"));
    }

    @Test
    void nothingSampledIsUnknown() {
        assertEquals(Cause.UNKNOWN, judge(260, 250, 0, 0, 0, Thread.State.RUNNABLE, "x#y"));
    }
}
