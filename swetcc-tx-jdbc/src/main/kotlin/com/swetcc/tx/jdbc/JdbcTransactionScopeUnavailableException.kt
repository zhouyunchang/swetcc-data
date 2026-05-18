package com.swetcc.tx.jdbc

public class JdbcTransactionScopeUnavailableException(
    message: String,
) : JdbcTransactionException(message)
