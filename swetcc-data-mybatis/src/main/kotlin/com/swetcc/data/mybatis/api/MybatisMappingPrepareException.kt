package com.swetcc.data.mybatis.api

public class MybatisMappingPrepareException(
    public val id: MybatisMappingSchemaId,
    cause: Throwable,
) : MybatisMappingException("Failed to prepare MyBatis mapping for id '$id'.", cause)
