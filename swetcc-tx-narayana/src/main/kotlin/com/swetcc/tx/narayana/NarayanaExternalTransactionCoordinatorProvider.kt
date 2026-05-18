package com.swetcc.tx.narayana

import com.swetcc.tx.core.TransactionCoordinator
import com.swetcc.tx.integration.ExternalTransactionCoordinatorProvider

public class NarayanaExternalTransactionCoordinatorProvider : ExternalTransactionCoordinatorProvider {
    public override val name: String = "narayana"

    public override fun createCoordinator(properties: Map<String, String>): TransactionCoordinator {
        val timeoutSeconds = properties["timeoutSeconds"]?.toIntOrNull()
        return NarayanaTransactionCoordinatorFactory(
            properties = NarayanaCoordinatorProperties(timeoutSeconds = timeoutSeconds),
        ).create()
    }
}
