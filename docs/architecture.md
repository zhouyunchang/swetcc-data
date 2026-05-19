# SWETCC Data Platform Architecture

The platform is built around one hard separation:

```text
ResourceKey selects runtime resources.
MappingId selects persistence metadata.
Session managers combine MappingId + ResourceKey at call time.
```

## Resource Layer

`swetcc-data-core` owns only resource identity, provider registration, resolution, caching, and lifecycle. It has no JDBC, ORM, transaction, session, tenant, or mapping concepts.

`swetcc-data-jdbc` adapts JDBC `DataSource` and optional `XADataSource` instances into core resources. It does not know which MyBatis or Hibernate mapping will use a data source.

## Transaction Layer

`swetcc-tx-core` owns transaction scope, propagation, participants, synchronization, and coordinator factories. It does not depend on resource or ORM modules.

`swetcc-tx-jdbc` binds JDBC connections into active transaction scopes by `ResourceKey`. `swetcc-tx-narayana` adds XA enlistment using the optional XA data source attached to a JDBC resource.

## Mapping Layer

MyBatis and Hibernate mappings register persistence metadata only.

MyBatis `MybatisMappingDefinition` contains mapper types, XML mapper locations, environment id, and configuration customizers. It does not contain a `ResourceKey`.

Hibernate `HibernateMappingDefinition` contains entity types, Hibernate properties, and bootstrap customizers. It does not contain a `ResourceKey`.

## Runtime Composition

Runtime session managers receive both identifiers explicitly:

```kotlin
mybatisSessionManager.withSession(mappingId, resourceKey) { session -> ... }
hibernateSessionManager.withSession(mappingId, resourceKey) { session -> ... }
```

This lets one mapping run against multiple resources and one resource serve multiple mappings without coupling their registrations.

## Bootstrap

`swetcc-data-bootstrap` is a wiring convenience module. It composes resource manager, transaction manager, JDBC manager, MyBatis mapping/session managers, and Hibernate mapping/session managers without moving those responsibilities into `swetcc-data-core`.
