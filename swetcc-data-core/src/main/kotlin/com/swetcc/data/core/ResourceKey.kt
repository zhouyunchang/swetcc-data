package com.swetcc.data.core

/**
 * Stable identity for a cached [Resource].
 *
 * Implementations must be immutable value objects. [equals] and [hashCode]
 * participate in cache identity, so every value that distinguishes one
 * resource from another must be included in those implementations.
 */
public interface ResourceKey {
    public val id: String
}
