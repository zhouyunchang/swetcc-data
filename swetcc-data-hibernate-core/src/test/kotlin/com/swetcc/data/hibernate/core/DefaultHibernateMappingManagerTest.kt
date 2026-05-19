package com.swetcc.data.hibernate.core

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.core.ResourceKey
import com.swetcc.data.hibernate.api.DuplicateHibernateMappingException
import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.api.HibernateMappingNotFoundException
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSources
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.io.PrintWriter
import java.lang.reflect.Proxy
import java.sql.Connection
import java.util.logging.Logger
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.hibernate.cfg.JdbcSettings

class DefaultHibernateMappingManagerTest {
    @Test
    fun registersAndGetsMappingDefinitionWithoutDatasourceCoupling() {
        val manager = DefaultHibernateMappingManager()
        val definition = HibernateMappingDefinition(
            id = OrdersMapping,
            entityTypes = setOf(OrderEntity::class.java),
            properties = hibernateProperties(),
        )

        manager.register(definition)

        assertSame(definition, manager.get(OrdersMapping))
        assertFalse(
            HibernateMappingDefinition::class.java.declaredFields.any { field ->
                ResourceKey::class.java.isAssignableFrom(field.type)
            },
            "Hibernate mapping metadata must not carry a ResourceKey.",
        )
    }

    @Test
    fun failsWhenRegisteringDuplicateMappingId() {
        val manager = DefaultHibernateMappingManager()
        manager.register(HibernateMappingDefinition(id = OrdersMapping, properties = hibernateProperties()))

        val error = assertFailsWith<DuplicateHibernateMappingException> {
            manager.register(HibernateMappingDefinition(id = OrdersMapping, properties = hibernateProperties()))
        }

        assertEquals(OrdersMapping, error.id)
    }

    @Test
    fun failsWhenGettingMissingMapping() {
        val manager = DefaultHibernateMappingManager()

        val error = assertFailsWith<HibernateMappingNotFoundException> {
            manager.get(OrdersMapping)
        }

        assertEquals(OrdersMapping, error.id)
    }

    @Test
    fun preparesAnnotatedEntitiesIntoDatasourceLessSessionFactoryTemplate() {
        val manager = DefaultHibernateMappingManager()
        manager.register(
            HibernateMappingDefinition(
                id = OrdersMapping,
                entityTypes = setOf(OrderEntity::class.java),
                properties = hibernateProperties(),
            ),
        )

        val template = manager.prepare(OrdersMapping)

        assertEquals(OrdersMapping, template.definition.id)
        assertTrue(template.sessionFactory.isOpen)
        assertNotNull(
            template.sessionFactory.metamodel.entities.singleOrNull { entityType ->
                entityType.javaType == OrderEntity::class.java
            },
        )
        assertSame(template, manager.prepare(OrdersMapping))
    }

    @Test
    fun directSessionCombinesOneMappingWithMultipleResourceKeysAtCallTime() {
        val mappingManager = DefaultHibernateMappingManager()
        mappingManager.register(
            HibernateMappingDefinition(
                id = OrdersMapping,
                entityTypes = setOf(OrderEntity::class.java),
                properties = hibernateProperties(),
            ),
        )
        val resources = DefaultResourceManager()
        val main = RecordingDataSource()
        val audit = RecordingDataSource()
        resources.register(
            JdbcDataSources.builder()
                .register(MainResource, main)
                .register(AuditResource, audit)
                .provider(),
        )
        val sessionManager = DirectHibernateSessionManager(
            mappingManager = mappingManager,
            resourceManager = resources,
        )

        sessionManager.withSession(OrdersMapping, MainResource) { session ->
            assertTrue(session.isOpen)
        }
        sessionManager.withSession(OrdersMapping, AuditResource) { session ->
            assertTrue(session.isOpen)
        }

        assertEquals(1, main.openCount)
        assertEquals(1, audit.openCount)
        assertEquals(1, main.closeCount)
        assertEquals(1, audit.closeCount)
    }

    @Test
    fun removesPreparedTemplateAndDefinition() {
        val manager = DefaultHibernateMappingManager()
        manager.register(HibernateMappingDefinition(id = OrdersMapping, properties = hibernateProperties()))
        val template = manager.prepare(OrdersMapping)

        assertTrue(manager.remove(OrdersMapping))

        assertTrue(template.sessionFactory.isClosed)
        assertFailsWith<HibernateMappingNotFoundException> {
            manager.get(OrdersMapping)
        }
        assertFalse(manager.remove(OrdersMapping))
    }

    @Test
    fun closeDestroysAllMappingsAndPreparedTemplates() {
        val manager = DefaultHibernateMappingManager()
        manager.register(HibernateMappingDefinition(id = OrdersMapping, properties = hibernateProperties()))
        manager.register(HibernateMappingDefinition(id = AuditMapping, properties = hibernateProperties()))
        val template = manager.prepare(OrdersMapping)

        manager.close()

        assertTrue(template.sessionFactory.isClosed)
        assertFailsWith<HibernateMappingNotFoundException> {
            manager.get(OrdersMapping)
        }
        assertFailsWith<HibernateMappingNotFoundException> {
            manager.prepare(AuditMapping)
        }
    }

    private class RecordingDataSource : DataSource {
        var openCount: Int = 0
        var closeCount: Int = 0

        override fun getConnection(): Connection {
            openCount += 1
            return Proxy.newProxyInstance(
                Connection::class.java.classLoader,
                arrayOf(Connection::class.java),
            ) { _, method, _ ->
                when (method.name) {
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
    }

    @Entity(name = "OrderEntity")
    @Table(name = "orders")
    open class OrderEntity {
        @Id
        open var id: Long = 0

        open var name: String = ""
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
