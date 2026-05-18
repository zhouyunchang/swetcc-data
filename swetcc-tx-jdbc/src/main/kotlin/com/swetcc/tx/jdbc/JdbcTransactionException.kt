package com.swetcc.tx.jdbc

public open class JdbcTransactionException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
