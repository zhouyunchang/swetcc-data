package com.swetcc.tx.narayana

import com.arjuna.ats.jta.TransactionManager
import com.arjuna.ats.jta.UserTransaction
import javax.transaction.xa.XAResource

internal class DefaultNarayanaTransactionDriver : NarayanaTransactionDriver {
    private val userTransaction: jakarta.transaction.UserTransaction = UserTransaction.userTransaction()
    private val transactionManager: jakarta.transaction.TransactionManager = TransactionManager.transactionManager()

    override fun begin(timeoutSeconds: Int?) {
        if (timeoutSeconds != null) {
            userTransaction.setTransactionTimeout(timeoutSeconds)
        }
        userTransaction.begin()
    }

    override fun enlistResource(resource: XAResource): Boolean {
        val transaction = transactionManager.transaction ?: return false
        return transaction.enlistResource(resource)
    }

    override fun commit() {
        userTransaction.commit()
    }

    override fun rollback() {
        val currentStatus = status()
        if (currentStatus == jakarta.transaction.Status.STATUS_ACTIVE ||
            currentStatus == jakarta.transaction.Status.STATUS_MARKED_ROLLBACK
        ) {
            transactionManager.rollback()
        }
    }

    override fun status(): Int = transactionManager.status
}
