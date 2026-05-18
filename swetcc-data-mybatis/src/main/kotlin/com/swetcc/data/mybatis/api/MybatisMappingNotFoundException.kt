package com.swetcc.data.mybatis.api

public class MybatisMappingNotFoundException(
    public val id: MybatisMappingSchemaId,
) : MybatisMappingException("MyBatis mapping is not registered for id '$id'.")
