package com.swetcc.data.mybatis.api

import org.apache.ibatis.session.SqlSessionFactory

public data class MybatisMappingTemplate(
    public val definition: MybatisMappingDefinition,
    public val sqlSessionFactory: SqlSessionFactory,
)
