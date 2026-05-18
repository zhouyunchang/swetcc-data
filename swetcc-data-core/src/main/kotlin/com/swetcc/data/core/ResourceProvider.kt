package com.swetcc.data.core

public interface ResourceProvider<T : ResourceKey> {
    public val registration: ResourceRegistration<T>

    public fun resolve(key: T): Resource

    public fun supports(key: ResourceKey): Boolean = registration.supports(key)

    public fun resolveUntyped(key: ResourceKey): Resource {
        if (!registration.supports(key)) {
            throw ProviderKeyTypeMismatchException(registration = registration, key = key)
        }

        @Suppress("UNCHECKED_CAST")
        return resolve(key as T)
    }
}
