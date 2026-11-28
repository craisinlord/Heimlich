package com.craisinlord.heimlich.core;

public interface ContextDescriber {
    ContextInfo describe(ContextKind kind, Object value);
}
