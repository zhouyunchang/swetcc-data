package com.swetcc.data.mybatis.core

import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.api.MybatisMappingPrepareException
import com.swetcc.data.mybatis.api.MybatisMappingTemplate
import java.io.PrintWriter
import java.sql.Connection
import java.sql.SQLFeatureNotSupportedException
import java.util.Properties
import java.util.logging.Logger
import javax.sql.DataSource
import org.apache.ibatis.builder.xml.XMLMapperBuilder
import org.apache.ibatis.mapping.Environment
import org.apache.ibatis.session.Configuration
import org.apache.ibatis.session.SqlSessionFactoryBuilder
import org.apache.ibatis.transaction.managed.ManagedTransactionFactory

public class MybatisTemplateFactoryBuilder {
    public fun build(definition: MybatisMappingDefinition): MybatisMappingTemplate =
        try {
            val configuration = Configuration(
                Environment(
                    definition.environmentId,
                    managedTransactionFactory(closeConnection = false),
                    UnsupportedDataSource,
                ),
            )
            definition.configurationCustomizers.forEach { customizer ->
                customizer.customize(configuration)
            }
            definition.mapperTypes.forEach { mapperType ->
                configuration.addMapper(mapperType)
            }
            definition.mapperLocations.forEach { location ->
                location.openStream().use { stream ->
                    XMLMapperBuilder(stream, configuration, location.id, configuration.sqlFragments).parse()
                }
            }
            MybatisMappingTemplate(
                definition = definition,
                sqlSessionFactory = SqlSessionFactoryBuilder().build(configuration),
            )
        } catch (error: Throwable) {
            throw MybatisMappingPrepareException(definition.id, error)
        }

    private fun managedTransactionFactory(closeConnection: Boolean): ManagedTransactionFactory {
        val transactionFactory = ManagedTransactionFactory()
        transactionFactory.setProperties(
            Properties().apply {
                setProperty("closeConnection", closeConnection.toString())
            },
        )
        return transactionFactory
    }
}

private object UnsupportedDataSource : DataSource {
    override fun getConnection(): Connection =
        throw UnsupportedOperationException("MyBatis mapping templates are datasource-less.")

    override fun getConnection(username: String?, password: String?): Connection =
        throw UnsupportedOperationException("MyBatis mapping templates are datasource-less.")

    override fun getLogWriter(): PrintWriter? = null

    override fun setLogWriter(out: PrintWriter?) {
    }

    override fun setLoginTimeout(seconds: Int) {
    }

    override fun getLoginTimeout(): Int = 0

    override fun getParentLogger(): Logger = Logger.getGlobal()

    override fun <T : Any?> unwrap(iface: Class<T>?): T =
        throw SQLFeatureNotSupportedException("Unsupported datasource cannot unwrap $iface.")

    override fun isWrapperFor(iface: Class<*>?): Boolean = false
}
