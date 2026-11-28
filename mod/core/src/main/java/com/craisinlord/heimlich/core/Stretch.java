package com.craisinlord.heimlich.core;

public record Stretch(String side, int sequence, long startNanos, long endNanos, long busyNanos, long cpuNanos, ChunkRequest chunkRequest) {
}
