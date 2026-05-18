package com.swetcc.tx.core

public interface TransactionResourceScope {
    public fun getResource(key: Any): Any?

    public fun bindResource(key: Any, resource: Any)

    public fun unbindResource(key: Any): Any?

    public fun hasResource(key: Any): Boolean
}
