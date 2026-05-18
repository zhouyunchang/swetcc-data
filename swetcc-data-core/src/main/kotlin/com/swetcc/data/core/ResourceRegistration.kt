package com.swetcc.data.core

import kotlin.reflect.KClass

public data class ResourceRegistration<T : ResourceKey>(
    public val keyType: KClass<T>,
    public val alias: String,
    public val description: String = "",
) {
    init {
        require(alias.isNotBlank()) { "Resource provider alias must not be blank." }
    }

    public fun supports(key: ResourceKey): Boolean = keyType.isInstance(key)
}
