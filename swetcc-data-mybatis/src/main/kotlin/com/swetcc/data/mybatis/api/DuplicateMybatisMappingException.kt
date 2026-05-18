package com.swetcc.data.mybatis.api

public class DuplicateMybatisMappingException(
    public val id: MybatisMappingSchemaId,
) : MybatisMappingException("MyBatis mapping is already registered for id '$id'.")
