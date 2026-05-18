package com.swetcc.tx.core

public interface TransactionObserver {
    public fun transactionBegan(scope: TransactionScope) {
    }

    public fun transactionCommitted(scope: TransactionScope) {
    }

    public fun transactionRolledBack(scope: TransactionScope) {
    }

    public fun transactionFailed(scope: TransactionScope, error: Throwable) {
    }
}
