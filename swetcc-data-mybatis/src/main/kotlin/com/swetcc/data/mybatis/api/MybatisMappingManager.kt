package com.swetcc.data.mybatis.api

public interface MybatisMappingManager : AutoCloseable {
    public fun register(definition: MybatisMappingDefinition)

    public fun get(id: MybatisMappingSchemaId): MybatisMappingDefinition

    public fun prepare(id: MybatisMappingSchemaId): MybatisMappingTemplate

    public fun remove(id: MybatisMappingSchemaId): Boolean

    public override fun close()
}
