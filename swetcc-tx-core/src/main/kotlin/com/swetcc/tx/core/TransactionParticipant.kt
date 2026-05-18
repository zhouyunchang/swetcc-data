package com.swetcc.tx.core

public interface TransactionParticipant {
    public val name: String
        get() = this::class.qualifiedName ?: this::class.simpleName ?: "transaction-participant"

    public val order: Int
        get() = 0

    public fun prepare(scope: TransactionScope) {
    }

    public fun commit(scope: TransactionScope) {
    }

    public fun rollback(scope: TransactionScope) {
    }

    public fun close(scope: TransactionScope) {
    }
}
