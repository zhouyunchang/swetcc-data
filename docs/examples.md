# SWETCC Data Platform Examples

## Separate Registration

Register resources and mappings independently:

```kotlin
val runtime = DataPlatformBootstrap.builder()
    .registerResourceProvider(
        JdbcDataSources.builder()
            .register(JdbcDataSourceKey("main"), mainDataSource)
            .register(JdbcDataSourceKey("audit"), auditDataSource)
            .provider(),
    )
    .registerMybatisMapping(
        MybatisMappingDefinition(
            id = MybatisMappingSchemaId("orders"),
            mapperTypes = setOf(OrderMapper::class.java),
        ),
    )
    .registerHibernateMapping(
        HibernateMappingDefinition(
            id = HibernateMappingSchemaId("orders"),
            entityTypes = setOf(OrderEntity::class.java),
            properties = mapOf("hibernate.dialect" to "org.hibernate.dialect.H2Dialect"),
        ),
    )
    .build()
```

Preparing mappings does not resolve data sources:

```kotlin
runtime.mybatisMappingManager.prepare(MybatisMappingSchemaId("orders"))
runtime.hibernateMappingManager.prepare(HibernateMappingSchemaId("orders"))
```

## Runtime Combination

Combine mapping id and resource key only when executing:

```kotlin
runtime.mybatisMapperExecutor.withMapper(
    mappingId = MybatisMappingSchemaId("orders"),
    resourceKey = JdbcDataSourceKey("main"),
    mapperType = OrderMapper::class.java,
) { mapper ->
    mapper.findById(1)
}
```

The same mapping can target another resource:

```kotlin
runtime.mybatisMapperExecutor.withMapper(
    mappingId = MybatisMappingSchemaId("orders"),
    resourceKey = JdbcDataSourceKey("audit"),
    mapperType = OrderMapper::class.java,
) { mapper ->
    mapper.findById(1)
}
```

Hibernate follows the same rule:

```kotlin
runtime.hibernateSessionManager.withSession(
    mappingId = HibernateMappingSchemaId("orders"),
    resourceKey = JdbcDataSourceKey("main"),
) { session ->
    session.find(OrderEntity::class.java, 1L)
}
```
