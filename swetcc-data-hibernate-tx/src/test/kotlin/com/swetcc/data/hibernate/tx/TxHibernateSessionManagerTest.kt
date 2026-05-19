package com.swetcc.data.hibernate.tx

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.hibernate.core.DefaultHibernateMappingManager
import com.swetcc.data.hibernate.core.DirectHibernateSessionManager
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSources
import com.swetcc.tx.core.DefaultTransactionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.DefaultJdbcConnectionManager
import java.io.PrintWriter
import java.lang.reflect.Proxy
import java.sql.Connection
import java.util.logging.Logger
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.hibernate.Session
import org.hibernate.cfg.JdbcSettings

class TxHibernateSessionManagerTest {
    @Test
    fun delegatesToDirectSessionManagerOutsideTransaction() {
        val runtime = newRuntime(
            HibernateMappingDefinition(
                id = OrdersMapping,
                properties = hibernateProperties(),
            ),
        )

        runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
            assertTrue(session.isOpen)
        }

        assertEquals(1, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).closeCount)
        assertEquals(0, runtime.dataSources.getValue(MainResource).commitCount)
    }

    @Test
    fun reusesTransactionBoundSessionForSameMappingAndResourceKey() {
        val runtime = newRuntime(
            HibernateMappingDefinition(
                id = OrdersMapping,
                properties = hibernateProperties(),
            ),
            HibernateMappingDefinition(
                id = AuditMapping,
                properties = hibernateProperties(),
            ),
        )
        lateinit var firstOrdersMain: Session
        lateinit var ordersAudit: Session
        lateinit var auditMain: Session

        runtime.transactionManager.transaction {
            runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
                firstOrdersMain = session
                assertTrue(session.isOpen)
            }
            runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
                assertSame(firstOrdersMain, session)
            }
            runtime.sessionManager.withSession(OrdersMapping, AuditResource) { session ->
                ordersAudit = session
                assertNotSame(firstOrdersMain, session)
            }
            runtime.sessionManager.withSession(AuditMapping, MainResource) { session ->
                auditMain = session
                assertNotSame(firstOrdersMain, session)
                assertNotSame(ordersAudit, session)
            }
        }

        assertFalse(firstOrdersMain.isOpen)
        assertFalse(ordersAudit.isOpen)
        assertFalse(auditMain.isOpen)
        assertEquals(1, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).commitCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).commitCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).closeCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).closeCount)
    }

    private data class Runtime(
        val transactionManager: TransactionManager,
        val sessionManager: TxHibernateSessionManager,
        val dataSources: Map<JdbcDataSourceKey, RecordingDataSource>,
    )

    private fun newRuntime(vararg definitions: HibernateMappingDefinition): Runtime {
        val transactionManager = DefaultTransactionManager(idGenerator = { "hibernate-tx" })
        val resourceManager = DefaultResourceManager()
        val dataSources = mapOf(
            MainResource to RecordingDataSource(),
            AuditResource to RecordingDataSource(),
        )
        val builder = JdbcDataSources.builder()
        dataSources.forEach { (key, dataSource) ->
            builder.register(key, dataSource)
        }
        resourceManager.register(builder.provider())

        val mappingManager = DefaultHibernateMappingManager()
        definitions.forEach(mappingManager::register)
        val jdbcConnectionManager = DefaultJdbcConnectionManager(
            resourceManager = resourceManager,
            transactionManager = transactionManager,
        )
        return Runtime(
            transactionManager = transactionManager,
            sessionManager = TxHibernateSessionManager(
                mappingManager = mappingManager,
                directSessionManager = DirectHibernateSessionManager(
                    mappingManager = mappingManager,
                    resourceManager = resourceManager,
                ),
                jdbcConnectionManager = jdbcConnectionManager,
                transactionManager = transactionManager,
            ),
            dataSources = dataSources,
        )
    }

    private class RecordingDataSource : DataSource {
        var openCount: Int = 0
        var commitCount: Int = 0
        var rollbackCount: Int = 0
        var closeCount: Int = 0

        override fun getConnection(): Connection {
            openCount += 1
            return recordingConnection()
        }

        override fun getConnection(username: String?, password: String?): Connection =
            getConnection()

        override fun getLogWriter(): PrintWriter? = null

        override fun setLogWriter(out: PrintWriter?) {
        }

        override fun setLoginTimeout(seconds: Int) {
        }

        override fun getLoginTimeout(): Int = 0

        override fun getParentLogger(): Logger = Logger.getGlobal()

        override fun <T : Any?> unwrap(iface: Class<T>?): T? = null

        override fun isWrapperFor(iface: Class<*>?): Boolean = false

        private fun recordingConnection(): Connection {
            var autoCommit = true
            var closed = false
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
                        closed = true
                        closeCount += 1
                        Unit
                    }
                    "isClosed" -> closed
                    "isWrapperFor" -> false
                    "unwrap" -> null
                    else -> defaultValue(method.returnType)
                }
            } as Connection
        }
    }

    private companion object {
        val OrdersMapping = HibernateMappingSchemaId("orders")
        val AuditMapping = HibernateMappingSchemaId("audit")
        val MainResource = JdbcDataSourceKey("main")
        val AuditResource = JdbcDataSourceKey("audit")

        fun hibernateProperties(): Map<String, Any> =
            mapOf(
                JdbcSettings.DIALECT to "org.hibernate.dialect.H2Dialect",
                "hibernate.hbm2ddl.auto" to "none",
                "hibernate.show_sql" to "false",
            )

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
}
