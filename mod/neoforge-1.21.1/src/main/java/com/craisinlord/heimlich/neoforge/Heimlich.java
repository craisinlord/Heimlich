package com.craisinlord.heimlich.neoforge;

import com.craisinlord.heimlich.core.ChunkWaits;
import com.craisinlord.heimlich.core.ContextInfo;
import com.craisinlord.heimlich.core.ContextKind;
import com.craisinlord.heimlich.core.FreezeListener;
import com.craisinlord.heimlich.core.FreezeRecord;
import com.craisinlord.heimlich.core.Signals;
import com.craisinlord.heimlich.core.Verdicts;
import com.craisinlord.heimlich.core.WatchedThread;
import com.craisinlord.heimlich.core.Watcher;
import com.craisinlord.heimlich.neoforge.guard.Guards;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

public final class Heimlich {
    public static final WatchedThread SERVER = new WatchedThread("server", 250);
    public static final ChunkWaits WAITS = new ChunkWaits(SERVER, 50);
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final List<FreezeListener> LISTENERS = new CopyOnWriteArrayList<>();
    private static Watcher watcher;
    private static volatile long freezes;
    private static volatile long longFreezes;

    private Heimlich() {
    }

    public static void addListener(FreezeListener listener) {
        LISTENERS.add(listener);
    }

    static synchronized void start() {
        if (watcher == null) {
            watcher = new Watcher(new Signals(), new Verdicts(Set.of(
                    "net.minecraft.server.level.ServerChunkCache",
                    "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")), Heimlich::describe, new Sink());
        }
        WAITS.listen(Guards::onChunkWait);
        HeimlichConfig.apply();
        Guards.startWith(System.getProperty("heimlich.guards"));
        Guards.resetCounters();
        WAITS.reset();
        freezes = 0;
        longFreezes = 0;
        watcher.watch(SERVER);
        watcher.start();
    }

    static synchronized void stop() {
        SERVER.stop();
        Guards.forget();
        if (watcher != null) {
            watcher.stop();
            watcher = null;
        }
    }

    public static long freezes() {
        return freezes;
    }

    public static long longFreezes() {
        return longFreezes;
    }

    private static ContextInfo describe(ContextKind kind, Object value) {
        if (value instanceof Entity entity) {
            return new ContextInfo(kind, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), entity.blockPosition().toShortString());
        }
        if (value instanceof BlockEntity blockEntity) {
            return new ContextInfo(kind, String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType())),
                    blockEntity.getBlockPos().toShortString());
        }
        return new ContextInfo(kind, String.valueOf(value), null);
    }

    private static final class Sink implements FreezeListener {
        @Override
        public void onFreeze(FreezeRecord record) {
            freezes++;
            if (record.busyMs() >= 1000) {
                longFreezes++;
            }
            for (FreezeListener listener : LISTENERS) {
                listener.onFreeze(record);
            }
            append(record);
            if (record.busyMs() >= 1000) {
                LOGGER.warn("[Heimlich] {} froze {} s: {} ({})", record.side(), String.format(Locale.ROOT, "%.1f", record.busyMs() / 1000.0),
                        record.cause(), record.confidence());
            }
        }

        @Override
        public void onHang(String side, long busyMs, String report) {
            try {
                Path folder = Files.createDirectories(FMLPaths.GAMEDIR.get().resolve("heimlich/reports"));
                Path temp = Files.createTempFile(folder, "hang", ".tmp");
                Files.writeString(temp, report);
                Files.move(temp, folder.resolve("hang-" + System.currentTimeMillis() + ".txt"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOGGER.error("[Heimlich] could not write a hang report", e);
            }
            for (FreezeListener listener : LISTENERS) {
                listener.onHang(side, busyMs, report);
            }
        }

        private static void append(FreezeRecord record) {
            try {
                Path folder = Files.createDirectories(FMLPaths.GAMEDIR.get().resolve("heimlich"));
                Files.writeString(folder.resolve("history.jsonl"), GSON.toJson(record) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                LOGGER.error("[Heimlich] could not write history", e);
            }
        }
    }
}
