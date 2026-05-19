package com.swetcc.data.hibernate.api

public data class HibernateMappingDefinition(
    public val id: HibernateMappingSchemaId,
    public val entityTypes: Set<Class<*>> = emptySet(),
    public val properties: Map<String, Any> = emptyMap(),
    public val metadataSourcesCustomizers: List<HibernateMetadataSourcesCustomizer> = emptyList(),
    public val sessionFactoryBuilderCustomizers: List<HibernateSessionFactoryBuilderCustomizer> = emptyList(),
)
