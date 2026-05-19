package com.swetcc.data.mybatis.api

import com.swetcc.data.core.ResourceKey

public interface MybatisMapperExecutor {
    public fun <M : Any, T> withMapper(
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        mapperType: Class<M>,
        block: (M) -> T,
    ): T
}
