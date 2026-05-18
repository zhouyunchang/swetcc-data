package com.swetcc.tx.core

public class TransactionSynchronizationException(
    transactionId: String,
    phase: String,
    cause: Throwable,
) : TransactionException(
    message = "Transaction '$transactionId' synchronization failed during $phase.",
    cause = cause,
)
