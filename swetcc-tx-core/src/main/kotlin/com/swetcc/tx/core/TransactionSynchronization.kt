package com.swetcc.tx.core

public interface TransactionSynchronization {
    public fun beforeCommit(scope: TransactionScope) {
    }

    public fun afterCommit(scope: TransactionScope) {
    }

    public fun afterRollback(scope: TransactionScope) {
    }

    public fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
    }
}
