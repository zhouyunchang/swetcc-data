package com.swetcc.tx.integration

public class ExternalTransactionJdbcConnectionManagerResolverNotFoundException(
    public val name: String,
) : RuntimeException("External transaction JDBC connection manager resolver '$name' is not registered.")
