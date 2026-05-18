package com.swetcc.tx.core

public class TransactionRollbackException(
    transactionId: String,
    failures: List<TransactionParticipantException>,
) : TransactionException(
    message = "Transaction '$transactionId' rollback failed with ${failures.size} participant failure(s).",
) {
    init {
        failures.forEach(::addSuppressed)
    }
}
