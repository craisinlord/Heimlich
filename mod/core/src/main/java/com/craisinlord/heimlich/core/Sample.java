package com.craisinlord.heimlich.core;

import java.util.List;

public record Sample(long atNanos, Thread.State state, StackTraceElement[] frames, List<ContextInfo> contexts, String lockOwner) {
}
