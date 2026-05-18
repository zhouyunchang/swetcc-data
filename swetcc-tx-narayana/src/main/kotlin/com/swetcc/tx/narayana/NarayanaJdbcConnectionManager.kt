package com.swetcc.tx.narayana

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.core.ResourceManager
import com.swetcc.data.jdbc.JdbcDataSourceResource
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.core.TransactionResourceScope
import com.swetcc.tx.core.TransactionScope
import com.swetcc.tx.core.TransactionStatus
import com.swetcc.tx.core.TransactionSynchronization
import com.swetcc.tx.core.TransactionSynchronizationScope
import com.swetcc.tx.jdbc.JdbcConnectionManager
import java.sql.Connection
import javax.sql.XAConnection

public class NarayanaJdbcConnectionManager(
    private val resourceManager: ResourceManager,
    private val transactionManager: TransactionManager,
    private val driverFactory: () -> NarayanaTransactionDriver = ::DefaultNarayanaTransactionDriver,
) : JdbcConnectionManager {
    public override fun getConnection(key: ResourceKey, participantOrder: Int?): Connection {
        val scope = transactionManager.currentOrNull()
        if (scope == null || !scope.active) {
            return jdbcResource(key).dataSource.connection
        }
        return getTransactionalConnection(key = key, scope = scope)
    }

    private fun getTransactionalConnection(key: ResourceKey, scope: TransactionScope): Connection {
        val resourceScope = scope as? TransactionResourceScope
            ?: error("Current transaction scope does not support resource binding.")
        val synchronizationScope = scope as? TransactionSynchronizationScope
            ?: error("Current transaction scope does not support synchronization callbacks.")
        val bindingKey = XaConnectionBindingKey(key)

        resourceScope.getResource(bindingKey)?.let { resource ->
            return resource as Connection
        }

        val xaDataSource = jdbcResource(key).xaDataSource
            ?: throw NarayanaXaResourceUnavailableException(key)
        val xaConnection = xaDataSource.xaConnection
        val connection = xaConnection.connection
        try {
            connection.autoCommit = false
            val enlisted = driverFactory().enlistResource(xaConnection.xaResource)
            if (!enlisted) {
                throw IllegalStateException("Failed to enlist XAResource for resource '${key.id}'.")
            }
            resourceScope.bindResource(bindingKey, connection)
            synchronizationScope.registerSynchronization(
                XaConnectionCleanupSynchronization(
                    resourceScope = resourceScope,
                    bindingKey = bindingKey,
                    xaConnection = xaConnection,
                ),
            )
            return connection
        } catch (error: Throwable) {
            runCatching { xaConnection.close() }
            throw error
        }
    }

    private fun jdbcResource(key: ResourceKey): JdbcDataSourceResource =
        resourceManager.resolve(key) as? JdbcDataSourceResource
            ?: error("Resource '${key.id}' is not a JDBC datasource resource.")

    private data class XaConnectionBindingKey(
        val key: ResourceKey,
    )

    private class XaConnectionCleanupSynchronization(
        private val resourceScope: TransactionResourceScope,
        private val bindingKey: XaConnectionBindingKey,
        private val xaConnection: XAConnection,
    ) : TransactionSynchronization {
        override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
            resourceScope.unbindResource(bindingKey)
            xaConnection.close()
        }
    }
}
