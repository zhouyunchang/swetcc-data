package com.swetcc.data.jdbc

import com.swetcc.data.core.Resource
import com.swetcc.data.core.ResourceProvider
import com.swetcc.data.core.ResourceRegistration
import javax.sql.DataSource

public class JdbcDataSourceProvider(
    private val dataSources: Map<JdbcDataSourceKey, DataSource>,
) : ResourceProvider<JdbcDataSourceKey> {
    override val registration: ResourceRegistration<JdbcDataSourceKey> =
        ResourceRegistration(
            keyType = JdbcDataSourceKey::class,
            alias = "jdbc-data-source",
            description = "JDBC DataSource provider",
        )

    override fun resolve(key: JdbcDataSourceKey): Resource {
        val dataSource = dataSources[key]
            ?: throw JdbcDataSourceNotFoundException(key = key, registeredKeys = dataSources.keys)
        return JdbcDataSourceResource(key = key, dataSource = dataSource)
    }
}
