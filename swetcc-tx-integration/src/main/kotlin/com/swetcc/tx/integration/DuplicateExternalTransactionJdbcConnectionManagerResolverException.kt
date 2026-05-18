package com.swetcc.tx.integration

public class DuplicateExternalTransactionJdbcConnectionManagerResolverException(
    public val name: String,
) : RuntimeException("External transaction JDBC connection manager resolver '$name' is already registered.")
