package com.swetcc.tx.integration

import com.swetcc.data.core.ResourceManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager

public interface ExternalTransactionJdbcConnectionManagerResolver {
    public val name: String

    public fun create(
        resourceManager: ResourceManager,
        transactionManager: TransactionManager,
    ): JdbcConnectionManager
}
