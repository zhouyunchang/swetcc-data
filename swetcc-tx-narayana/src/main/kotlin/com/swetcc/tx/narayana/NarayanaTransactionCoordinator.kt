package com.swetcc.tx.narayana

import com.swetcc.tx.core.TransactionCoordinator
import com.swetcc.tx.core.TransactionScope
import jakarta.transaction.Status

public class NarayanaTransactionCoordinator(
    private val delegate: TransactionCoordinator = com.swetcc.tx.core.DefaultTransactionCoordinator(),
    private val driver: NarayanaTransactionDriver = DefaultNarayanaTransactionDriver(),
    timeoutSeconds: Int? = null,
) : TransactionCoordinator {
    init {
        driver.begin(timeoutSeconds)
    }

    public override fun commit(scope: TransactionScope) {
        try {
            delegate.commit(scope)
            driver.commit()
        } catch (error: Throwable) {
            rollbackDriverIfNeeded()
            throw error
        }
    }

    public override fun rollback(scope: TransactionScope) {
        try {
            delegate.rollback(scope)
        } finally {
            rollbackDriverIfNeeded()
        }
    }

    public override fun close(scope: TransactionScope) {
        delegate.close(scope)
    }

    private fun rollbackDriverIfNeeded() {
        val status = driver.status()
        if (status == Status.STATUS_ACTIVE || status == Status.STATUS_MARKED_ROLLBACK) {
            driver.rollback()
        }
    }
}
