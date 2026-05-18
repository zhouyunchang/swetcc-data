package com.swetcc.data.core

public interface Resource : AutoCloseable {
    public val key: ResourceKey

    public override fun close()
}
