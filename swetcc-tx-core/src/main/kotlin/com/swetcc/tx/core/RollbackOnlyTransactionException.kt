package com.swetcc.tx.core

public class RollbackOnlyTransactionException(
    transactionId: String,
    reason: String? = null,
) : TransactionException(
    buildString {
        append("Transaction '")
        append(transactionId)
        append("' was marked rollback-only.")
        if (!reason.isNullOrBlank()) {
            append(" Reason: ")
            append(reason)
        }
    },
)
