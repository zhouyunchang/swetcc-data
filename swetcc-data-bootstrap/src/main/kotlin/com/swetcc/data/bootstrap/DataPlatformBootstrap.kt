package com.swetcc.data.bootstrap

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.core.ResourceKey
import com.swetcc.data.core.ResourceManager
import com.swetcc.data.core.ResourceProvider
import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.core.DefaultHibernateMappingManager
import com.swetcc.data.hibernate.core.DirectHibernateSessionManager
import com.swetcc.data.hibernate.tx.TxHibernateSessionManager
import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.core.DefaultMybatisMapperExecutor
import com.swetcc.data.mybatis.core.DefaultMybatisMappingManager
import com.swetcc.data.mybatis.core.DefaultMybatisSessionManager
import com.swetcc.tx.core.DefaultTransactionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.DefaultJdbcConnectionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager

public class DataPlatformBootstrap private constructor() {
    public companion object {
        public fun builder(): Builder = Builder()
    }

    public class Builder {
        private val resourceProviders: MutableList<ResourceProvider<out ResourceKey>> = mutableListOf()
        private val mybatisMappings: MutableList<MybatisMappingDefinition> = mutableListOf()
        private val hibernateMappings: MutableList<HibernateMappingDefinition> = mutableListOf()

        public fun registerResourceProvider(provider: ResourceProvider<out ResourceKey>): Builder =
            apply {
                resourceProviders += provider
            }

        public fun registerMybatisMapping(definition: MybatisMappingDefinition): Builder =
            apply {
                mybatisMappings += definition
            }

        public fun registerHibernateMapping(definition: HibernateMappingDefinition): Builder =
            apply {
                hibernateMappings += definition
            }

        public fun build(): DataPlatformRuntime {
            val resourceManager = DefaultResourceManager()
            resourceProviders.forEach { provider ->
                resourceManager.registerUntyped(provider)
            }

            val transactionManager: TransactionManager = DefaultTransactionManager()
            val jdbcConnectionManager: JdbcConnectionManager = DefaultJdbcConnectionManager(
                resourceManager = resourceManager,
                transactionManager = transactionManager,
            )
            val mybatisMappingManager = DefaultMybatisMappingManager()
            mybatisMappings.forEach(mybatisMappingManager::register)
            val mybatisSessionManager = DefaultMybatisSessionManager(
                mappingManager = mybatisMappingManager,
                jdbcConnectionManager = jdbcConnectionManager,
                transactionManager = transactionManager,
            )
            val hibernateMappingManager = DefaultHibernateMappingManager()
            hibernateMappings.forEach(hibernateMappingManager::register)
            val directHibernateSessionManager = DirectHibernateSessionManager(
                mappingManager = hibernateMappingManager,
                resourceManager = resourceManager,
            )
            val hibernateSessionManager = TxHibernateSessionManager(
                mappingManager = hibernateMappingManager,
                directSessionManager = directHibernateSessionManager,
                jdbcConnectionManager = jdbcConnectionManager,
                transactionManager = transactionManager,
            )

            return DataPlatformRuntime(
                resourceManager = resourceManager,
                transactionManager = transactionManager,
                jdbcConnectionManager = jdbcConnectionManager,
                mybatisMappingManager = mybatisMappingManager,
                mybatisSessionManager = mybatisSessionManager,
                mybatisMapperExecutor = DefaultMybatisMapperExecutor(mybatisSessionManager),
                hibernateMappingManager = hibernateMappingManager,
                directHibernateSessionManager = directHibernateSessionManager,
                hibernateSessionManager = hibernateSessionManager,
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun ResourceManager.registerUntyped(provider: ResourceProvider<out ResourceKey>) {
            register(provider as ResourceProvider<ResourceKey>)
        }
    }
}
