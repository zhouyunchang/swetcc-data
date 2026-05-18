package com.swetcc.data.jdbc

import javax.sql.DataSource

public object JdbcDataSources {
    public fun builder(): Builder = Builder()

    public class Builder {
        private val dataSources: MutableMap<JdbcDataSourceKey, DataSource> = linkedMapOf()

        public fun register(key: JdbcDataSourceKey, dataSource: DataSource): Builder {
            if (dataSources.containsKey(key)) {
                throw DuplicateJdbcDataSourceRegistrationException(key)
            }
            dataSources[key] = dataSource
            return this
        }

        public fun provider(): JdbcDataSourceProvider = JdbcDataSourceProvider(dataSources.toMap())
    }
}
