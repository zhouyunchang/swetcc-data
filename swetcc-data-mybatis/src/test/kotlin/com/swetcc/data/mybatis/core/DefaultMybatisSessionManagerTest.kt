package com.swetcc.data.mybatis.core

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSources
import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import com.swetcc.tx.core.DefaultTransactionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.DefaultJdbcConnectionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager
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
import org.apache.ibatis.annotations.Select
import org.apache.ibatis.session.SqlSession

class DefaultMybatisSessionManagerTest {
    @Test
    fun combinesOneMappingWithMultipleResourceKeysAtCallTime() {
        val runtime = newRuntime(
            MybatisMappingDefinition(
                id = OrdersMapping,
                mapperTypes = setOf(OrderMapper::class.java),
            ),
        )

        runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
            assertTrue(session.configuration.hasMapper(OrderMapper::class.java))
        }
        runtime.sessionManager.withSession(OrdersMapping, AuditResource) { session ->
            assertTrue(session.configuration.hasMapper(OrderMapper::class.java))
        }

        assertEquals(1, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).closeCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).closeCount)
    }

    @Test
    fun combinesMultipleMappingsWithSameResourceKeyAtCallTime() {
        val runtime = newRuntime(
            MybatisMappingDefinition(
                id = OrdersMapping,
                mapperTypes = setOf(OrderMapper::class.java),
            ),
            MybatisMappingDefinition(
                id = AuditMapping,
                mapperTypes = setOf(AuditMapper::class.java),
            ),
        )

        runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
            assertTrue(session.configuration.hasMapper(OrderMapper::class.java))
            assertFalse(session.configuration.hasMapper(AuditMapper::class.java))
        }
        runtime.sessionManager.withSession(AuditMapping, MainResource) { session ->
            assertFalse(session.configuration.hasMapper(OrderMapper::class.java))
            assertTrue(session.configuration.hasMapper(AuditMapper::class.java))
        }

        assertEquals(2, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(2, runtime.dataSources.getValue(MainResource).closeCount)
    }

    @Test
    fun keepsTransactionBoundSessionsIsolatedByMappingAndResourceKey() {
        val runtime = newRuntime(
            MybatisMappingDefinition(
                id = OrdersMapping,
                mapperTypes = setOf(OrderMapper::class.java),
            ),
            MybatisMappingDefinition(
                id = AuditMapping,
                mapperTypes = setOf(AuditMapper::class.java),
            ),
        )
        lateinit var firstOrdersMain: SqlSession

        runtime.transactionManager.transaction {
            runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
                firstOrdersMain = session
            }
            runtime.sessionManager.withSession(OrdersMapping, MainResource) { session ->
                assertSame(firstOrdersMain, session)
            }
            runtime.sessionManager.withSession(OrdersMapping, AuditResource) { session ->
                assertNotSame(firstOrdersMain, session)
            }
            runtime.sessionManager.withSession(AuditMapping, MainResource) { session ->
                assertNotSame(firstOrdersMain, session)
                assertTrue(session.configuration.hasMapper(AuditMapper::class.java))
            }
        }

        assertEquals(1, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).commitCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).commitCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).closeCount)
        assertEquals(1, runtime.dataSources.getValue(AuditResource).closeCount)
    }

    @Test
    fun executesMapperFromRequestedMappingAndResource() {
        val runtime = newRuntime(
            MybatisMappingDefinition(
                id = OrdersMapping,
                mapperTypes = setOf(OrderMapper::class.java),
            ),
        )

        val mapperMatches = runtime.mapperExecutor.withMapper(
            mappingId = OrdersMapping,
            resourceKey = MainResource,
            mapperType = OrderMapper::class.java,
        ) { mapper ->
            OrderMapper::class.java.isInstance(mapper)
        }

        assertTrue(mapperMatches)
        assertEquals(1, runtime.dataSources.getValue(MainResource).openCount)
        assertEquals(1, runtime.dataSources.getValue(MainResource).closeCount)
    }

    private data class Runtime(
        val transactionManager: TransactionManager,
        val sessionManager: DefaultMybatisSessionManager,
        val mapperExecutor: DefaultMybatisMapperExecutor,
        val dataSources: Map<JdbcDataSourceKey, RecordingDataSource>,
    )

    private fun newRuntime(vararg definitions: MybatisMappingDefinition): Runtime {
        val transactionManager = DefaultTransactionManager(idGenerator = { "mybatis-tx" })
        val resourceManager = DefaultResourceManager()
        val dataSources = mapOf(
            MainResource to RecordingDataSource(),
            AuditResource to RecordingDataSource(),
        )
        val builder = JdbcDataSources.builder()
        dataSources.forEach { (key, dataSource) ->
            builder.register(key = key, dataSource = dataSource)
        }
        resourceManager.register(builder.provider())

        val jdbcConnectionManager: JdbcConnectionManager = DefaultJdbcConnectionManager(
            resourceManager = resourceManager,
            transactionManager = transactionManager,
        )
        val mappingManager = DefaultMybatisMappingManager()
        definitions.forEach(mappingManager::register)
        val sessionManager = DefaultMybatisSessionManager(
            mappingManager = mappingManager,
            jdbcConnectionManager = jdbcConnectionManager,
            transactionManager = transactionManager,
        )
        return Runtime(
            transactionManager = transactionManager,
            sessionManager = sessionManager,
            mapperExecutor = DefaultMybatisMapperExecutor(sessionManager),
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

    private interface OrderMapper {
        @Select("select name from orders where id = #{id}")
        fun findName(id: Long): String
    }

    private interface AuditMapper {
        @Select("select message from audit_log where id = #{id}")
        fun findMessage(id: Long): String
    }

    private companion object {
        val OrdersMapping = MybatisMappingSchemaId("orders")
        val AuditMapping = MybatisMappingSchemaId("audit")
        val MainResource = JdbcDataSourceKey("main")
        val AuditResource = JdbcDataSourceKey("audit")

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
