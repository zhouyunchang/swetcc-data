package com.swetcc.tx.core

public open class TransactionException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
