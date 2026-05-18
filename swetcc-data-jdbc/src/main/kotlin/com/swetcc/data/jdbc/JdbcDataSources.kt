package com.swetcc.data.jdbc

import javax.sql.DataSource
import javax.sql.XADataSource

public object JdbcDataSources {
    public fun builder(): Builder = Builder()

    public class Builder {
        private val dataSources: MutableMap<JdbcDataSourceKey, Entry> = linkedMapOf()

        public fun register(
            key: JdbcDataSourceKey,
            dataSource: DataSource,
            xaDataSource: XADataSource? = null,
        ): Builder {
            if (dataSources.containsKey(key)) {
                throw DuplicateJdbcDataSourceRegistrationException(key)
            }
            dataSources[key] = Entry(dataSource = dataSource, xaDataSource = xaDataSource)
            return this
        }

        public fun provider(): JdbcDataSourceProvider =
            JdbcDataSourceProvider(
                dataSources = dataSources.mapValues { (_, entry) -> entry.dataSource },
                xaDataSources = dataSources.mapValues { (_, entry) -> entry.xaDataSource },
            )

        private data class Entry(
            val dataSource: DataSource,
            val xaDataSource: XADataSource?,
        )
    }
}
