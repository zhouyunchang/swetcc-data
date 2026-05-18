package com.swetcc.data.core

public interface ResourceManager : AutoCloseable {
    public fun <T : ResourceKey> register(provider: ResourceProvider<T>)

    public fun resolve(key: ResourceKey): Resource

    public fun close(key: ResourceKey): Boolean

    public override fun close()
}
