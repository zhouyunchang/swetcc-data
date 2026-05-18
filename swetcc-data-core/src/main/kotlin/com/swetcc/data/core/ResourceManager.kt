package com.swetcc.data.core

/**
 * Registers [ResourceProvider]s and resolves cached [Resource]s.
 *
 * Provider dispatch is exact by concrete [ResourceKey] class: a key resolves
 * through the provider whose [ResourceRegistration.keyType] equals `key::class`.
 * Supertypes and subtypes are not considered fallback matches.
 */
public interface ResourceManager : AutoCloseable {
    public fun <T : ResourceKey> register(provider: ResourceProvider<T>)

    public fun resolve(key: ResourceKey): Resource

    /**
     * Closes the cached resource for [key], or cancels an in-flight resolution
     * for [key]. Returns `true` when either a cached or pending entry existed.
     *
     * Calling this after [close] does not reopen the manager. Because [close]
     * clears cached and pending entries, a closed manager normally returns
     * `false` for [close] with a key.
     */
    public fun close(key: ResourceKey): Boolean

    /**
     * Closes the manager, cached resources, and any in-flight resolutions.
     * Waiters for pending resolutions are completed exceptionally.
     */
    public override fun close()
}
