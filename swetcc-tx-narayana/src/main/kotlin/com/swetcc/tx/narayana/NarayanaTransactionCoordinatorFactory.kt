package com.swetcc.tx.narayana

import com.swetcc.tx.core.DefaultTransactionCoordinator
import com.swetcc.tx.core.TransactionCoordinator
import com.swetcc.tx.core.TransactionCoordinatorFactory

public class NarayanaTransactionCoordinatorFactory(
    private val properties: NarayanaCoordinatorProperties = NarayanaCoordinatorProperties(),
    private val delegateFactory: TransactionCoordinatorFactory = TransactionCoordinatorFactory {
        DefaultTransactionCoordinator()
    },
    private val driverFactory: () -> NarayanaTransactionDriver = ::DefaultNarayanaTransactionDriver,
) : TransactionCoordinatorFactory {
    public override fun create(): TransactionCoordinator =
        NarayanaTransactionCoordinator(
            delegate = delegateFactory.create(),
            driver = driverFactory(),
            timeoutSeconds = properties.timeoutSeconds,
        )
}
