package com.swetcc.tx.jdbc

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.core.ResourceManager
import com.swetcc.data.jdbc.JdbcDataSourceResource
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.core.TransactionResourceScope
import com.swetcc.tx.core.TransactionScope
import java.sql.Connection

public class DefaultJdbcConnectionManager(
    private val resourceManager: ResourceManager,
    private val transactionManager: TransactionManager,
) : JdbcConnectionManager {
    public override fun getConnection(
        key: ResourceKey,
        participantOrder: Int?,
    ): Connection {
        val scope = transactionManager.currentOrNull()
        if (scope == null || !scope.active) {
            return openConnection(key = key, transactional = false)
        }
        return getTransactionalConnection(
            key = key,
            scope = scope,
            participantOrder = participantOrder,
        )
    }

    private fun getTransactionalConnection(
        key: ResourceKey,
        scope: TransactionScope,
        participantOrder: Int?,
    ): Connection {
        val resourceScope = scope as? TransactionResourceScope
            ?: throw JdbcTransactionScopeUnavailableException(
                "Current transaction scope does not support JDBC resource binding.",
            )
        val bindingKey = JdbcConnectionBindingKey(key)
        resourceScope.getResource(bindingKey)?.let { resource ->
            return resource as? Connection
                ?: throw JdbcTransactionScopeUnavailableException(
                    "JDBC resource binding for '${key.id}' is not a Connection.",
                )
        }

        val connection = openConnection(key = key, transactional = true)
        try {
            resourceScope.bindResource(bindingKey, connection)
            scope.register(
                JdbcTransactionParticipant(
                    key = key,
                    connection = connection,
                    order = participantOrder ?: 0,
                ),
            )
        } catch (error: Throwable) {
            resourceScope.unbindResource(bindingKey)
            runCatching { connection.close() }
            throw error
        }
        return connection
    }

    private fun openConnection(key: ResourceKey, transactional: Boolean): Connection =
        try {
            val resource = resourceManager.resolve(key)
            val jdbcResource = resource as? JdbcDataSourceResource
                ?: throw IllegalStateException(
                    "Resource '${key.id}' is ${resource::class.qualifiedName}, not ${JdbcDataSourceResource::class.qualifiedName}.",
                )
            val connection = jdbcResource.dataSource.connection
            configureConnection(key = key, connection = connection, transactional = transactional)
        } catch (error: JdbcConnectionAcquireException) {
            throw error
        } catch (error: Throwable) {
            throw JdbcConnectionAcquireException(key = key, cause = error)
        }

    private fun configureConnection(
        key: ResourceKey,
        connection: Connection,
        transactional: Boolean,
    ): Connection =
        try {
            if (transactional) {
                connection.autoCommit = false
            }
            connection
        } catch (error: Throwable) {
            runCatching { connection.close() }
            throw JdbcConnectionAcquireException(key = key, cause = error)
        }

    private data class JdbcConnectionBindingKey(
        val key: ResourceKey,
    )
}
