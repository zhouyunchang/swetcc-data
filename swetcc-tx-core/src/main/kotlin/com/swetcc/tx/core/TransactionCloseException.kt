package com.swetcc.tx.core

public class TransactionCloseException(
    transactionId: String,
    failures: List<TransactionParticipantException>,
) : TransactionException(
    message = "Transaction '$transactionId' close failed with ${failures.size} participant failure(s).",
) {
    init {
        failures.forEach(::addSuppressed)
    }
}
