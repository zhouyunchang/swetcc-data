package com.swetcc.data.bootstrap

import com.swetcc.data.core.Resource
import com.swetcc.data.core.ResourceKey
import com.swetcc.data.core.ResourceProvider
import com.swetcc.data.core.ResourceRegistration
import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSourceResource
import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import java.io.PrintWriter
import java.sql.Connection
import java.util.logging.Logger
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.hibernate.cfg.JdbcSettings

class DataPlatformBootstrapTest {
    @Test
    fun registersResourcesAndMappingsSeparately() {
        val resourceKey = JdbcDataSourceKey("main")
        val provider = CountingJdbcProvider(resourceKey)
        val mybatisMapping = MybatisMappingDefinition(id = MybatisMappingSchemaId("orders"))
        val hibernateMapping = HibernateMappingDefinition(
            id = HibernateMappingSchemaId("orders"),
            properties = hibernateProperties(),
        )

        val runtime = DataPlatformBootstrap.builder()
            .registerResourceProvider(provider)
            .registerMybatisMapping(mybatisMapping)
            .registerHibernateMapping(hibernateMapping)
            .build()

        assertSame(mybatisMapping, runtime.mybatisMappingManager.get(mybatisMapping.id))
        assertSame(hibernateMapping, runtime.hibernateMappingManager.get(hibernateMapping.id))
        assertTrue(runtime.resourceManager.resolve(resourceKey) is JdbcDataSourceResource)
        assertEquals(1, provider.resolveCount)
    }

    @Test
    fun preparingMappingsDoesNotResolveDatasourceProviders() {
        val resourceKey = JdbcDataSourceKey("main")
        val provider = CountingJdbcProvider(resourceKey)
        val mybatisMapping = MybatisMappingDefinition(id = MybatisMappingSchemaId("orders"))
        val hibernateMapping = HibernateMappingDefinition(
            id = HibernateMappingSchemaId("orders"),
            properties = hibernateProperties(),
        )

        val runtime = DataPlatformBootstrap.builder()
            .registerResourceProvider(provider)
            .registerMybatisMapping(mybatisMapping)
            .registerHibernateMapping(hibernateMapping)
            .build()

        runtime.mybatisMappingManager.prepare(mybatisMapping.id)
        runtime.hibernateMappingManager.prepare(hibernateMapping.id)

        assertEquals(0, provider.resolveCount)
    }

    private class CountingJdbcProvider(
        private val key: JdbcDataSourceKey,
    ) : ResourceProvider<JdbcDataSourceKey> {
        var resolveCount: Int = 0

        override val registration: ResourceRegistration<JdbcDataSourceKey> =
            ResourceRegistration(
                keyType = JdbcDataSourceKey::class,
                alias = "counting-jdbc",
            )

        override fun resolve(key: JdbcDataSourceKey): Resource {
            resolveCount += 1
            return JdbcDataSourceResource(
                key = this.key,
                dataSource = UnsupportedDataSource,
            )
        }
    }

    private object UnsupportedDataSource : DataSource {
        override fun getConnection(): Connection =
            throw UnsupportedOperationException("This test must not open JDBC connections.")

        override fun getConnection(username: String?, password: String?): Connection =
            throw UnsupportedOperationException("This test must not open JDBC connections.")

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

    private companion object {
        fun hibernateProperties(): Map<String, Any> =
            mapOf(
                JdbcSettings.DIALECT to "org.hibernate.dialect.H2Dialect",
                "hibernate.hbm2ddl.auto" to "none",
                "hibernate.show_sql" to "false",
            )
    }
}
