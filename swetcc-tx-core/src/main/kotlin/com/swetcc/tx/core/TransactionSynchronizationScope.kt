package com.swetcc.tx.core

public interface TransactionSynchronizationScope {
    public fun registerSynchronization(synchronization: TransactionSynchronization)
}
