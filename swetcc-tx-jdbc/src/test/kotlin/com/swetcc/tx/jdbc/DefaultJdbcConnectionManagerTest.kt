package com.swetcc.tx.jdbc

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.core.ResourceManager
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSources
import com.swetcc.tx.core.DefaultTransactionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.core.TransactionPropagation
import java.lang.reflect.Proxy
import java.sql.Connection
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultJdbcConnectionManagerTest {
    private companion object {
        fun defaultValue(returnType: Class<*>): Any? =
            when {
                returnType == java.lang.Boolean.TYPE -> false
                returnType == java.lang.Integer.TYPE -> 0
                returnType == java.lang.Long.TYPE -> 0L
                returnType == java.lang.Double.TYPE -> 0.0
                returnType == java.lang.Float.TYPE -> 0f
                returnType == java.lang.Short.TYPE -> 0.toShort()
                returnType == java.lang.Byte.TYPE -> 0.toByte()
                returnType == java.lang.Character.TYPE -> '\u0000'
                returnType == java.lang.Void.TYPE -> Unit
                else -> null
            }
    }

    @Test
    fun returnsFreshCallerOwnedConnectionsOutsideTransaction() {
        val recorder = ConnectionRecorder()
        val manager = newConnectionManager(recorder)
        val key = JdbcDataSourceKey("main")

        val first = manager.getConnection(key)
        val second = manager.getConnection(key)

        assertNotSame(first, second)
        assertEquals(2, recorder.openCount)
        assertEquals(0, recorder.commitCount)
        assertEquals(0, recorder.rollbackCount)
        assertEquals(0, recorder.closeCount)
    }

    @Test
    fun reusesSameConnectionForSameKeyInsideTransaction() {
        val recorder = ConnectionRecorder()
        val transactionManager = DefaultTransactionManager(idGenerator = { "tx-jdbc" })
        val manager = newConnectionManager(recorder, transactionManager)
        val key = JdbcDataSourceKey("main")

        transactionManager.transaction {
            val first = manager.getConnection(key)
            val second = manager.getConnection(key)

            assertSame(first, second)
            assertFalse(first.autoCommit)
        }

        assertEquals(1, recorder.openCount)
        assertEquals(1, recorder.commitCount)
        assertEquals(0, recorder.rollbackCount)
        assertEquals(1, recorder.closeCount)
    }

    @Test
    fun usesSeparateConnectionsForDifferentKeysInsideTransaction() {
        val recorder = ConnectionRecorder()
        val transactionManager = DefaultTransactionManager(idGenerator = { "tx-jdbc" })
        val manager = newConnectionManager(recorder, transactionManager)

        transactionManager.transaction {
            val main = manager.getConnection(JdbcDataSourceKey("main"))
            val audit = manager.getConnection(JdbcDataSourceKey("audit"))

            assertNotSame(main, audit)
        }

        assertEquals(2, recorder.openCount)
        assertEquals(2, recorder.commitCount)
        assertEquals(2, recorder.closeCount)
    }

    @Test
    fun requiresNewUsesDistinctConnectionAndRestoresOuterConnection() {
        val recorder = ConnectionRecorder()
        val transactionManager = DefaultTransactionManager(
            idGenerator = incrementalIds("tx-outer", "tx-inner"),
        )
        val manager = newConnectionManager(recorder, transactionManager)
        val key = JdbcDataSourceKey("main")

        transactionManager.transaction {
            val outer = manager.getConnection(key)

            transactionManager.transaction(TransactionPropagation.REQUIRES_NEW) {
                val inner = manager.getConnection(key)
                assertNotSame(outer, inner)
            }

            assertSame(outer, manager.getConnection(key))
        }

        assertEquals(2, recorder.openCount)
        assertEquals(2, recorder.commitCount)
        assertEquals(2, recorder.closeCount)
    }

    @Test
    fun rollsBackAndClosesTransactionalConnectionWhenBlockFails() {
        val recorder = ConnectionRecorder()
        val transactionManager = DefaultTransactionManager(idGenerator = { "tx-jdbc" })
        val manager = newConnectionManager(recorder, transactionManager)
        val key = JdbcDataSourceKey("main")

        assertFailsWith<IllegalStateException> {
            transactionManager.transaction {
                manager.getConnection(key)
                error("boom")
            }
        }

        assertEquals(0, recorder.commitCount)
        assertEquals(1, recorder.rollbackCount)
        assertEquals(1, recorder.closeCount)
    }

    @Test
    fun wrapsConnectionAcquireFailuresWithResourceKey() {
        val key = JdbcDataSourceKey("broken")
        val resourceManager = DefaultResourceManager()
        resourceManager.register(
            JdbcDataSources.builder()
                .register(key, FailingDataSource)
                .provider(),
        )
        val manager = DefaultJdbcConnectionManager(
            resourceManager = resourceManager,
            transactionManager = DefaultTransactionManager(),
        )

        val error = assertFailsWith<JdbcConnectionAcquireException> {
            manager.getConnection(key)
        }

        assertEquals(key, error.key)
        assertTrue(error.cause is IllegalStateException)
    }

    private fun newConnectionManager(
        recorder: ConnectionRecorder,
        transactionManager: TransactionManager = DefaultTransactionManager(),
    ): JdbcConnectionManager {
        val resourceManager: ResourceManager = DefaultResourceManager()
        val builder = JdbcDataSources.builder()
        listOf("main", "audit").forEach { id ->
            builder.register(JdbcDataSourceKey(id), recorder.newDataSource())
        }
        resourceManager.register(builder.provider())
        return DefaultJdbcConnectionManager(resourceManager, transactionManager)
    }

    private open class ConnectionRecorder {
        var openCount: Int = 0
        var commitCount: Int = 0
        var rollbackCount: Int = 0
        var closeCount: Int = 0

        fun newDataSource(): DataSource =
            Proxy.newProxyInstance(
                DataSource::class.java.classLoader,
                arrayOf(DataSource::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getConnection" -> newConnection()
                    "isWrapperFor" -> false
                    "unwrap" -> null
                    else -> defaultValue(method.returnType)
                }
            } as DataSource

        private fun newConnection(): Connection {
            openCount += 1
            var autoCommit = true
            return Proxy.newProxyInstance(
                Connection::class.java.classLoader,
                arrayOf(Connection::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getAutoCommit" -> autoCommit
                    "setAutoCommit" -> {
                        autoCommit = args?.get(0) as Boolean
                        Unit
                    }
                    "commit" -> {
                        commitCount += 1
                        Unit
                    }
                    "rollback" -> {
                        rollbackCount += 1
                        Unit
                    }
                    "close" -> {
                        closeCount += 1
                        Unit
                    }
                    "isClosed" -> false
                    "isWrapperFor" -> false
                    "unwrap" -> null
                    else -> defaultValue(method.returnType)
                }
            } as Connection
        }
    }

    private object FailingDataSource : DataSource {
        override fun getConnection(): Connection =
            throw IllegalStateException("cannot connect")

        override fun getConnection(username: String?, password: String?): Connection =
            throw IllegalStateException("cannot connect")

        override fun getLogWriter() = null

        override fun setLogWriter(out: java.io.PrintWriter?) {
        }

        override fun setLoginTimeout(seconds: Int) {
        }

        override fun getLoginTimeout(): Int = 0

        override fun getParentLogger(): java.util.logging.Logger =
            java.util.logging.Logger.getGlobal()

        override fun <T : Any?> unwrap(iface: Class<T>?): T? = null

        override fun isWrapperFor(iface: Class<*>?): Boolean = false
    }

    private fun incrementalIds(vararg ids: String): () -> String {
        val queue = ArrayDeque(ids.toList())
        return { queue.removeFirst() }
    }
}
