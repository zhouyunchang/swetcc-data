package com.swetcc.data.mybatis.core

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.mybatis.api.MybatisMappingManager
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import com.swetcc.data.mybatis.api.MybatisSessionManager
import com.swetcc.data.mybatis.api.MybatisSessionResourceKey
import com.swetcc.data.mybatis.api.MybatisTransactionScopeUnavailableException
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.core.TransactionResourceScope
import com.swetcc.tx.core.TransactionScope
import com.swetcc.tx.core.TransactionStatus
import com.swetcc.tx.core.TransactionSynchronization
import com.swetcc.tx.core.TransactionSynchronizationScope
import com.swetcc.tx.jdbc.JdbcConnectionManager
import java.sql.Connection
import org.apache.ibatis.session.SqlSession

public class DefaultMybatisSessionManager(
    private val mappingManager: MybatisMappingManager,
    private val jdbcConnectionManager: JdbcConnectionManager,
    private val transactionManager: TransactionManager,
) : MybatisSessionManager {
    public override fun <T> withSession(
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        block: (SqlSession) -> T,
    ): T {
        val scope = transactionManager.currentOrNull()
        if (scope == null || !scope.active) {
            return withIndependentSession(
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

    private fun <T> withIndependentSession(
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        block: (SqlSession) -> T,
    ): T {
        val connection = jdbcConnectionManager.getConnection(resourceKey)
        var session: SqlSession? = null
        var primaryFailure: Throwable? = null
        try {
            session = openSession(mappingId = mappingId, connection = connection)
            return block(session)
        } catch (error: Throwable) {
            primaryFailure = error
            throw error
        } finally {
            closeSessionAndConnection(
                session = session,
                connection = connection,
                primaryFailure = primaryFailure,
            )
        }
    }

    private fun <T> withTransactionBoundSession(
        scope: TransactionScope,
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        block: (SqlSession) -> T,
    ): T {
        val resourceScope = scope as? TransactionResourceScope
            ?: throw MybatisTransactionScopeUnavailableException(
                "Current transaction scope does not support MyBatis session binding.",
            )
        val synchronizationScope = scope as? TransactionSynchronizationScope
            ?: throw MybatisTransactionScopeUnavailableException(
                "Current transaction scope does not support MyBatis session synchronization.",
            )
        val bindingKey = MybatisSessionResourceKey(
            mappingId = mappingId,
            resourceKey = resourceKey,
        )
        resourceScope.getResource(bindingKey)?.let { resource ->
            val session = resource as? SqlSession
                ?: throw MybatisTransactionScopeUnavailableException(
                    "MyBatis session binding for '${mappingId.value}/${resourceKey.id}' is not a SqlSession.",
                )
            return blockWithRollbackMarker(scope = scope, block = { block(session) })
        }

        val connection = jdbcConnectionManager.getConnection(resourceKey)
        val session = openSession(mappingId = mappingId, connection = connection)
        var bound = false
        try {
            resourceScope.bindResource(bindingKey, session)
            bound = true
            synchronizationScope.registerSynchronization(
                MybatisSessionSynchronization(
                    bindingKey = bindingKey,
                    resourceScope = resourceScope,
                    session = session,
                ),
            )
            return blockWithRollbackMarker(scope = scope, block = { block(session) })
        } catch (error: Throwable) {
            if (!bound) {
                runCatching { session.close() }
            }
            if (scope.active) {
                scope.setRollbackOnly(error.message)
            }
            throw error
        }
    }

    private fun openSession(
        mappingId: MybatisMappingSchemaId,
        connection: Connection,
    ): SqlSession =
        mappingManager.prepare(mappingId).sqlSessionFactory.openSession(connection)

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

    private fun closeSessionAndConnection(
        session: SqlSession?,
        connection: Connection,
        primaryFailure: Throwable?,
    ) {
        var closeFailure: Throwable? = null
        session?.let { sqlSession ->
            closeFailure = appendFailure(closeFailure, runCatching { sqlSession.close() }.exceptionOrNull())
        }
        closeFailure = appendFailure(closeFailure, runCatching { connection.close() }.exceptionOrNull())
        if (primaryFailure == null) {
            closeFailure?.let { throw it }
        } else {
            closeFailure?.let(primaryFailure::addSuppressed)
        }
    }

    private fun appendFailure(primary: Throwable?, secondary: Throwable?): Throwable? =
        when {
            secondary == null -> primary
            primary == null -> secondary
            else -> primary.also { it.addSuppressed(secondary) }
        }

    private class MybatisSessionSynchronization(
        private val bindingKey: MybatisSessionResourceKey,
        private val resourceScope: TransactionResourceScope,
        private val session: SqlSession,
    ) : TransactionSynchronization {
        override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
            resourceScope.unbindResource(bindingKey)
            session.close()
        }
    }
}
