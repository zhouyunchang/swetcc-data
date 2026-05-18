package com.swetcc.data.jdbc

import com.swetcc.data.core.Resource
import com.swetcc.data.core.ResourceProvider
import com.swetcc.data.core.ResourceRegistration
import javax.sql.DataSource
import javax.sql.XADataSource

/**
 * Resolves JDBC [DataSource] resources from a construction-time snapshot.
 *
 * This provider owns the registered [DataSource] instances, not factories. The
 * public constructor defensively copies [dataSources], so later mutations to a
 * caller-owned mutable map do not change the provider's registry.
 *
 * Closing a resolved [JdbcDataSourceResource] closes the underlying [DataSource]
 * when it implements [AutoCloseable]. Treat that close as the terminal lifecycle
 * event for the provider-owned [DataSource] instance. Because this provider keeps
 * the instance itself, `ResourceManager.close(key)` evicts and closes the current
 * resource wrapper, but a later resolve for the same key creates a new wrapper
 * around the same [DataSource] instance. Introduce a factory-based provider if
 * fresh [DataSource] instances are required after close.
 */
public class JdbcDataSourceProvider(
    dataSources: Map<JdbcDataSourceKey, DataSource>,
    xaDataSources: Map<JdbcDataSourceKey, XADataSource?> = emptyMap(),
) : ResourceProvider<JdbcDataSourceKey> {
    private val dataSources: Map<JdbcDataSourceKey, DataSource> = dataSources.toMap()
    private val xaDataSources: Map<JdbcDataSourceKey, XADataSource?> = xaDataSources.toMap()

    override val registration: ResourceRegistration<JdbcDataSourceKey> =
        ResourceRegistration(
            keyType = JdbcDataSourceKey::class,
            alias = "jdbc-data-source",
            description = "JDBC DataSource provider",
        )

    override fun resolve(key: JdbcDataSourceKey): Resource {
        val dataSource = dataSources[key]
            ?: throw JdbcDataSourceNotFoundException(key = key, registeredKeys = dataSources.keys)
        return JdbcDataSourceResource(
            key = key,
            dataSource = dataSource,
            xaDataSource = xaDataSources[key],
        )
    }
}
