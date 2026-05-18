package com.swetcc.data.core

import kotlin.reflect.KClass

/**
 * Provider registration metadata.
 *
 * [keyType] is matched exactly against the concrete `key::class`; subclasses
 * and supertypes are intentionally not treated as fallback matches.
 */
public data class ResourceRegistration<T : ResourceKey>(
    public val keyType: KClass<T>,
    public val alias: String,
    public val description: String = "",
) {
    init {
        require(alias.isNotBlank()) { "Resource provider alias must not be blank." }
    }

    /**
     * Returns whether [key] has the exact concrete class registered by [keyType].
     */
    public fun supports(key: ResourceKey): Boolean = key::class == keyType
}
