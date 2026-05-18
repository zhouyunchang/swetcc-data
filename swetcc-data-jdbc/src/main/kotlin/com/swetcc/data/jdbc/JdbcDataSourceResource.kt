package com.swetcc.data.jdbc

import com.swetcc.data.core.Resource
import javax.sql.DataSource

public class JdbcDataSourceResource(
    override val key: JdbcDataSourceKey,
    public val dataSource: DataSource,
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
