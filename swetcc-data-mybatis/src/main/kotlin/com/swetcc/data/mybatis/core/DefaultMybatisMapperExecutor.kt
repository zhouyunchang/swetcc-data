package com.swetcc.data.mybatis.core

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.mybatis.api.MybatisMapperExecutor
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import com.swetcc.data.mybatis.api.MybatisSessionManager

public class DefaultMybatisMapperExecutor(
    private val sessionManager: MybatisSessionManager,
) : MybatisMapperExecutor {
    public override fun <M : Any, T> withMapper(
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        mapperType: Class<M>,
        block: (M) -> T,
    ): T =
        sessionManager.withSession(mappingId = mappingId, resourceKey = resourceKey) { session ->
            block(session.getMapper(mapperType))
        }
}
