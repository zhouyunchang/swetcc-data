package com.swetcc.tx.narayana

import com.swetcc.data.core.ResourceManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.integration.ExternalTransactionJdbcConnectionManagerResolver
import com.swetcc.tx.jdbc.JdbcConnectionManager

public class NarayanaExternalTransactionJdbcConnectionManagerResolver :
    ExternalTransactionJdbcConnectionManagerResolver {
    public override val name: String = "narayana"

    public override fun create(
        resourceManager: ResourceManager,
        transactionManager: TransactionManager,
    ): JdbcConnectionManager =
        NarayanaJdbcConnectionManager(
            resourceManager = resourceManager,
            transactionManager = transactionManager,
        )
}
