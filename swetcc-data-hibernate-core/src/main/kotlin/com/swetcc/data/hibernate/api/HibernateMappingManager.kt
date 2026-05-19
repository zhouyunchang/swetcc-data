package com.swetcc.data.hibernate.api

public interface HibernateMappingManager : AutoCloseable {
    public fun register(definition: HibernateMappingDefinition)

    public fun get(id: HibernateMappingSchemaId): HibernateMappingDefinition

    public fun prepare(id: HibernateMappingSchemaId): HibernateMappingTemplate

    public fun remove(id: HibernateMappingSchemaId): Boolean

    public override fun close()
}
