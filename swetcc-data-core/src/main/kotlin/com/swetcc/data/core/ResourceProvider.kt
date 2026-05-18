package com.swetcc.data.core

public interface ResourceProvider<T : ResourceKey> {
    public val registration: ResourceRegistration<T>

    public fun resolve(key: T): Resource

    /**
     * Registration helper for exact key support.
     *
     * [DefaultResourceManager] dispatches by [ResourceRegistration.keyType]
     * exact match and does not use this method for polymorphic fallback.
     */
    public fun supports(key: ResourceKey): Boolean = registration.supports(key)

    public fun resolveUntyped(key: ResourceKey): Resource {
        if (!registration.supports(key)) {
            throw ProviderKeyTypeMismatchException(registration = registration, key = key)
        }

        @Suppress("UNCHECKED_CAST")
        return resolve(key as T)
    }
}
