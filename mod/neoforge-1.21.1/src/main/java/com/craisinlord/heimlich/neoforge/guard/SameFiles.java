package com.craisinlord.heimlich.neoforge.guard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public final class SameFiles {
    private static final byte[] SEPARATOR = System.lineSeparator().getBytes(StandardCharsets.UTF_8);
    private static final AtomicLong SKIPPED = new AtomicLong();
    private static final AtomicLong WRITTEN = new AtomicLong();

    private SameFiles() {
    }

    public static boolean unchanged(Path path, List<String> lines) {
        try {
            if (!Files.isRegularFile(path)) {
                WRITTEN.incrementAndGet();
                return false;
            }
            ByteArrayOutputStream wanted = new ByteArrayOutputStream();
            for (String line : lines) {
                wanted.write(line.getBytes(StandardCharsets.UTF_8));
                wanted.write(SEPARATOR);
            }
            byte[] bytes = wanted.toByteArray();
            if (Files.size(path) == bytes.length && Arrays.equals(Files.readAllBytes(path), bytes)) {
                SKIPPED.incrementAndGet();
                return true;
            }
        } catch (IOException | RuntimeException e) {
            WRITTEN.incrementAndGet();
            return false;
        }
        WRITTEN.incrementAndGet();
        return false;
    }

    public static long skipped() {
        return SKIPPED.get();
    }

    public static long written() {
        return WRITTEN.get();
    }

    static void reset() {
        SKIPPED.set(0);
        WRITTEN.set(0);
    }
}
