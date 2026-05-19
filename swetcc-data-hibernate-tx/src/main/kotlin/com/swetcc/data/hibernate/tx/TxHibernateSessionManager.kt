package com.swetcc.data.hibernate.tx

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.hibernate.api.HibernateMappingManager
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.hibernate.api.HibernateSessionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.core.TransactionResourceScope
import com.swetcc.tx.core.TransactionScope
import com.swetcc.tx.core.TransactionStatus
import com.swetcc.tx.core.TransactionSynchronization
import com.swetcc.tx.core.TransactionSynchronizationScope
import com.swetcc.tx.jdbc.JdbcConnectionManager
import java.sql.Connection
import org.hibernate.Session
import org.hibernate.SessionFactory

public class TxHibernateSessionManager(
    private val mappingManager: HibernateMappingManager,
    private val directSessionManager: HibernateSessionManager,
    private val jdbcConnectionManager: JdbcConnectionManager,
    private val transactionManager: TransactionManager,
) : HibernateSessionManager {
    public override fun <T> withSession(
        mappingId: HibernateMappingSchemaId,
        resourceKey: ResourceKey,
        block: (Session) -> T,
    ): T {
        val scope = transactionManager.currentOrNull()
        if (scope == null || !scope.active) {
            return directSessionManager.withSession(
                mappingId = mappingId,
                resourceKey = resourceKey,
                block = block,
            )
        }
        return withTransactionBoundSession(
            scope = scope,
            mappingId = mappingId,
            resourceKey = resourceKey,
            block = block,
        )
    }

    private fun <T> withTransactionBoundSession(
        scope: TransactionScope,
        mappingId: HibernateMappingSchemaId,
        resourceKey: ResourceKey,
        block: (Session) -> T,
    ): T {
        val resourceScope = scope as? TransactionResourceScope
            ?: throw HibernateTxScopeUnavailableException(
                "Current transaction scope does not support Hibernate session binding.",
            )
        val synchronizationScope = scope as? TransactionSynchronizationScope
            ?: throw HibernateTxScopeUnavailableException(
                "Current transaction scope does not support Hibernate session synchronization.",
            )
        val bindingKey = HibernateSessionResourceKey(
            mappingId = mappingId,
            resourceKey = resourceKey,
        )
        resourceScope.getResource(bindingKey)?.let { resource ->
            val session = resource as? Session
                ?: throw HibernateTxScopeUnavailableException(
                    "Hibernate session binding for '${mappingId.value}/${resourceKey.id}' is not a Session.",
                )
            return blockWithRollbackMarker(scope = scope, block = { block(session) })
        }

        var session: Session? = null
        var bound = false
        var synchronizationRegistered = false
        try {
            session = openSession(
                sessionFactory = mappingManager.prepare(mappingId).sessionFactory,
                connection = jdbcConnectionManager.getConnection(resourceKey),
            )
            resourceScope.bindResource(bindingKey, session)
            bound = true
            synchronizationScope.registerSynchronization(
                HibernateSessionSynchronization(
                    bindingKey = bindingKey,
                    resourceScope = resourceScope,
                    session = session,
                ),
            )
            synchronizationRegistered = true
            return blockWithRollbackMarker(scope = scope, block = { block(session) })
        } catch (error: Throwable) {
            if (!synchronizationRegistered) {
                if (bound) {
                    resourceScope.unbindResource(bindingKey)
                }
                runCatching { session?.close() }
            }
            if (scope.active) {
                scope.setRollbackOnly(error.message)
            }
            throw error
        }
    }

    private fun openSession(
        sessionFactory: SessionFactory,
        connection: Connection,
    ): Session =
        sessionFactory.withOptions()
            .connection(TxCloseSuppressingConnection.wrap(connection))
            .openSession()

    private fun <T> blockWithRollbackMarker(
        scope: TransactionScope,
        block: () -> T,
    ): T =
        try {
            block()
        } catch (error: Throwable) {
            if (scope.active) {
                scope.setRollbackOnly(error.message)
            }
            throw error
        }

    private class HibernateSessionSynchronization(
        private val bindingKey: HibernateSessionResourceKey,
        private val resourceScope: TransactionResourceScope,
        private val session: Session,
    ) : TransactionSynchronization {
        override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
            resourceScope.unbindResource(bindingKey)
            session.close()
        }
    }
}
