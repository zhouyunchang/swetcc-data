package com.swetcc.tx.integration

public interface ExternalTransactionCoordinatorRegistry {
    public fun register(provider: ExternalTransactionCoordinatorProvider)

    public fun get(name: String): ExternalTransactionCoordinatorProvider

    public fun contains(name: String): Boolean
}
