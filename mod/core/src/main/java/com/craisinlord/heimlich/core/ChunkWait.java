package com.craisinlord.heimlich.core;

import java.util.List;

public record ChunkWait(long nanos, ChunkRequest request, Object source, List<StackWalker.StackFrame> stack) {
}
