package com.swetcc.data.jdbc

import com.swetcc.data.core.Resource
import javax.sql.DataSource
import javax.sql.XADataSource

/**
 * Resource wrapper for a provider-owned JDBC [DataSource] instance.
 *
 * [close] closes [dataSource] when it implements [AutoCloseable]. Treat that as
 * the terminal lifecycle event for this [DataSource] instance; resolving the same
 * key again through the current instance-based provider contract may create a new
 * wrapper around the same already-closed [DataSource].
 */
public class JdbcDataSourceResource(
    override val key: JdbcDataSourceKey,
    public val dataSource: DataSource,
    public val xaDataSource: XADataSource? = null,
) : Resource {
    override fun close() {
        if (dataSource is AutoCloseable) {
            try {
                dataSource.close()
            } catch (error: Throwable) {
                throw JdbcDataSourceCloseException(key = key, cause = error)
            }
        }
    }
}
