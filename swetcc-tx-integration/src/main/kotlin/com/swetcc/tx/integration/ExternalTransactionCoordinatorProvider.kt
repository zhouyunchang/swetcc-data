package com.swetcc.tx.integration

import com.swetcc.tx.core.TransactionCoordinator

public interface ExternalTransactionCoordinatorProvider {
    public val name: String

    public fun createCoordinator(properties: Map<String, String> = emptyMap()): TransactionCoordinator
}
