package com.swetcc.data.bootstrap

import com.swetcc.data.core.ResourceManager
import com.swetcc.data.hibernate.api.HibernateMappingManager
import com.swetcc.data.hibernate.api.HibernateSessionManager
import com.swetcc.data.mybatis.api.MybatisMapperExecutor
import com.swetcc.data.mybatis.api.MybatisMappingManager
import com.swetcc.data.mybatis.api.MybatisSessionManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager

public data class DataPlatformRuntime(
    public val resourceManager: ResourceManager,
    public val transactionManager: TransactionManager,
    public val jdbcConnectionManager: JdbcConnectionManager,
    public val mybatisMappingManager: MybatisMappingManager,
    public val mybatisSessionManager: MybatisSessionManager,
    public val mybatisMapperExecutor: MybatisMapperExecutor,
    public val hibernateMappingManager: HibernateMappingManager,
    public val directHibernateSessionManager: HibernateSessionManager,
    public val hibernateSessionManager: HibernateSessionManager,
) : AutoCloseable {
    override fun close() {
        hibernateMappingManager.close()
        mybatisMappingManager.close()
        resourceManager.close()
    }
}
