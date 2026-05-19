package com.swetcc.data.mybatis.api

import com.swetcc.data.core.ResourceKey
import org.apache.ibatis.session.SqlSession

public interface MybatisSessionManager {
    public fun <T> withSession(
        mappingId: MybatisMappingSchemaId,
        resourceKey: ResourceKey,
        block: (SqlSession) -> T,
    ): T
}
