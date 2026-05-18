package com.swetcc.tx.core

public interface TransactionManager {
    public fun current(): TransactionScope

    public fun currentOrNull(): TransactionScope?

    public fun <T> transaction(
        propagation: TransactionPropagation = TransactionPropagation.REQUIRED,
        block: TransactionScope.() -> T,
    ): T

    public suspend fun <T> inTransaction(
        propagation: TransactionPropagation = TransactionPropagation.REQUIRED,
        block: suspend TransactionScope.() -> T,
    ): T
}
