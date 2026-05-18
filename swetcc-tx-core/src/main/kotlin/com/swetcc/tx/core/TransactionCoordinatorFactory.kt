package com.swetcc.tx.core

public fun interface TransactionCoordinatorFactory {
    public fun create(): TransactionCoordinator
}
