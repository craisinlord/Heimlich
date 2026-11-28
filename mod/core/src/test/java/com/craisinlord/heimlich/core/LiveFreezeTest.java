package com.craisinlord.heimlich.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LiveFreezeTest {
    private static volatile long sink;
    private final WatchedThread watched = new WatchedThread("server", 250);
    private final LinkedBlockingQueue<FreezeRecord> records = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<String> hangs = new LinkedBlockingQueue<>();
    private final SynchronousQueue<Job> jobs = new SynchronousQueue<>();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private Watcher watcher;

    interface Job {
        void run() throws Exception;
    }

    @BeforeEach
    void setUp() {
        watcher = new Watcher(new Signals(), new Verdicts(Set.of("fake.ChunkCache")),
                (kind, value) -> new ContextInfo(kind, value.toString(), null),
                new FreezeListener() {
                    @Override
                    public void onFreeze(FreezeRecord record) {
                        records.add(record);
                    }

                    @Override
                    public void onHang(String side, long busyMs, String report) {
                        hangs.add(report);
                    }
                });
        watcher.watch(watched);
        watcher.start();
        Thread thread = new Thread(() -> {
            while (running.get()) {
                try {
                    Job job = jobs.poll(50, TimeUnit.MILLISECONDS);
                    watched.beginStretch();
                    if (job != null) {
                        job.run();
                    }
                    watched.beginStretch();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            watched.stop();
        }, "fake server");
        thread.setDaemon(true);
        thread.start();
    }

    @AfterEach
    void tearDown() {
        running.set(false);
        watcher.stop();
    }

    private FreezeRecord freeze(Job job) throws Exception {
        jobs.put(job);
        FreezeRecord record = records.poll(20, TimeUnit.SECONDS);
        assertNotNull(record);
        System.out.println(record.cause() + " " + record.busyMs() + " ms cpu " + record.cpuMs() + " gc " + record.gcMs() + " late " + record.lateMs()
                + " samples " + record.samplesTaken() + "/" + record.samplesExpected() + " " + record.confidence());
        return record;
    }

    private static void spin(long ms) {
        long end = System.nanoTime() + ms * 1_000_000L;
        long x = 1;
        while (System.nanoTime() < end) {
            for (int i = 0; i < 1000; i++) {
                x = x * 31 + 7;
            }
        }
        sink = x;
    }

    @Test
    void work() throws Exception {
        FreezeRecord record = freeze(() -> {
            boolean pushed = watched.push(ContextKind.ENTITY, "pig");
            spin(800);
            watched.pop(pushed);
        });
        assertEquals(Cause.WORK, record.cause());
        assertEquals("pig", record.context().id());
        assertEquals(800, record.busyMs(), 100);
        assertEquals(record, new Gson().fromJson(new Gson().toJson(record), FreezeRecord.class));
    }

    @Test
    void chunkWait() throws Exception {
        FreezeRecord record = freeze(() -> {
            boolean pushed = watched.push(ContextKind.CHUNK_WAIT, "chunk");
            LockSupport.parkNanos(800_000_000L);
            watched.pop(pushed);
        });
        assertEquals(Cause.CHUNK_WAIT, record.cause());
    }

    @Test
    void lock() throws Exception {
        Object monitor = new Object();
        FreezeRecord record = freeze(() -> {
            Thread holder = new Thread(() -> {
                synchronized (monitor) {
                    LockSupport.parkNanos(1_000_000_000L);
                }
            }, "lock holder");
            holder.start();
            Thread.sleep(30);
            synchronized (monitor) {
                sink++;
            }
        });
        assertEquals(Cause.LOCK, record.cause());
        assertEquals("lock holder", record.lockOwner());
    }

    @Test
    void socket() throws Exception {
        FreezeRecord record = freeze(() -> {
            try (ServerSocket server = new ServerSocket(0); Socket client = new Socket("localhost", server.getLocalPort())) {
                client.setSoTimeout(900);
                client.getInputStream().read();
            } catch (SocketTimeoutException expected) {
                sink++;
            }
        });
        assertEquals(Cause.NETWORK_OR_DISK, record.cause());
    }

    @Test
    void idleIsNotAFreeze() throws Exception {
        jobs.put(() -> {
            for (int i = 0; i < 45; i++) {
                watched.idleBegin();
                LockSupport.parkNanos(20_000_000L);
                watched.idleEnd();
            }
        });
        assertEquals(null, records.poll(2, TimeUnit.SECONDS));
    }

    @Test
    void oneLongIdleWaitIsAFreeze() throws Exception {
        FreezeRecord record = freeze(() -> {
            watched.idleBegin();
            LockSupport.parkNanos(900_000_000L);
            watched.idleEnd();
        });
        assertTrue(record.busyMs() >= 700 && record.busyMs() <= 900, "busy " + record.busyMs());
    }

    @Test
    void hangReportComesBeforeTheEnd() throws Exception {
        jobs.put(() -> spin(11_500));
        String report = hangs.poll(11, TimeUnit.SECONDS);
        assertNotNull(report);
        assertTrue(report.contains("spin"));
        FreezeRecord record = records.poll(5, TimeUnit.SECONDS);
        assertNotNull(record);
        assertEquals(Cause.WORK, record.cause());
        assertTrue(record.coverage() > 0.8);
        assertFalse(record.stacks().isEmpty());
    }
}
