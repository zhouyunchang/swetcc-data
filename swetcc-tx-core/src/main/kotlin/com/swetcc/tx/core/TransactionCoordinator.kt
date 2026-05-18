package com.swetcc.tx.core

public interface TransactionCoordinator {
    public fun commit(scope: TransactionScope)

    public fun rollback(scope: TransactionScope)

    public fun close(scope: TransactionScope) {
    }
}
