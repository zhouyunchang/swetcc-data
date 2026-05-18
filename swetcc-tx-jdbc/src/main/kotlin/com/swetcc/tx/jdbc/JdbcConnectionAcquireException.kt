package com.swetcc.tx.jdbc

import com.swetcc.data.core.ResourceKey

public class JdbcConnectionAcquireException(
    public val key: ResourceKey,
    cause: Throwable,
) : JdbcTransactionException("Failed to acquire JDBC connection for resource '${key.id}'.", cause)
