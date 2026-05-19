package com.swetcc.data.mybatis.api

import com.swetcc.data.core.ResourceKey

public data class MybatisSessionResourceKey(
    public val mappingId: MybatisMappingSchemaId,
    public val resourceKey: ResourceKey,
)
