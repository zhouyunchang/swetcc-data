package com.swetcc.tx.core

public class TransactionClosedException(
    transactionId: String,
    status: TransactionStatus,
) : TransactionException("Transaction '$transactionId' is closed with status $status.")
