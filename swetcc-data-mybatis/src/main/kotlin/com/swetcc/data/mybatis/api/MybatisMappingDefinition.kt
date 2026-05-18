package com.swetcc.data.mybatis.api

public data class MybatisMappingDefinition(
    public val id: MybatisMappingSchemaId,
    public val environmentId: String = id.value,
    public val mapperTypes: Set<Class<*>> = emptySet(),
    public val mapperLocations: List<MybatisMapperLocation> = emptyList(),
    public val configurationCustomizers: List<MybatisConfigurationCustomizer> = emptyList(),
) {
    init {
        require(environmentId.isNotBlank()) { "MyBatis environment id must not be blank." }
    }
}
