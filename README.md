# SWETCC Data Platform

This repository is an independent Gradle multi-module scaffold for the next-generation SWETCC data and transaction platform. It does not depend on the existing SWETCC monorepo layout and is intended to evolve data/resource, transaction, and mapping integrations separately.

## Build Prerequisites

- Use the checked-in Gradle wrapper. The wrapper currently targets Gradle 9.4.1 bin distribution and pins the official distribution SHA-256 in `gradle/wrapper/gradle-wrapper.properties`.
- Java toolchains are provisioned through Gradle's Foojay resolver convention plugin, so a local JDK 25 installation is not required when Gradle can download toolchains.
- Run verification from the repository root:

```powershell
.\gradlew.bat projects --no-daemon
.\gradlew.bat build --no-daemon --warning-mode all
```

## Module Map

| Module | Purpose |
| --- | --- |
| `swetcc-data-core` | Pure resource registration and resolution model. No JDBC, mapping, transaction, or session concepts. |
| `swetcc-data-jdbc` | JDBC resource adapters built on top of `swetcc-data-core`. |
| `swetcc-tx-core` | Core transaction abstractions. |
| `swetcc-tx-jdbc` | JDBC transaction integration over `swetcc-tx-core` and `swetcc-data-jdbc`. |
| `swetcc-tx-integration` | Cross-cutting transaction integration registry/composition layer. It currently includes the JDBC transaction manager resolver registration point through `swetcc-tx-jdbc`; later non-JDBC integrations can extend or split this surface. |
| `swetcc-tx-narayana` | Narayana-backed transaction integration. |
| `swetcc-data-mybatis` | MyBatis mapping integration. |
| `swetcc-data-hibernate-core` | Hibernate resource/session integration foundations. |
| `swetcc-data-hibernate-tx` | Hibernate transaction integration. |
| `swetcc-data-hibernate` | Public Hibernate composition module. |
| `swetcc-data-bootstrap` | Bootstrap/composition module for wiring feature modules together. It is not a BOM and does not intentionally expose every underlying module as public API. |

## Architecture And Examples

- [Architecture](docs/architecture.md) describes the resource/mapping/runtime composition split.
- [Examples](docs/examples.md) shows separate registration and explicit `(mappingId, resourceKey)` execution.

## Dependency Direction And Boundaries

Data/resource registration is independent from mapping registration. Mapping managers such as MyBatis or Hibernate integration components must not select data sources themselves; they consume already-resolved resources through the appropriate data and transaction integration layers.

Dependency direction should stay layered:

- Data modules build from `swetcc-data-core` toward concrete resource and mapper integrations.
- Transaction modules build from `swetcc-tx-core` toward JDBC and higher-level integration composition.
- `swetcc-tx-integration` expresses the cross-cutting transaction integration registry. Its current dependency on `swetcc-tx-jdbc` is deliberate scaffold direction for JDBC manager resolver registration, not a claim that the module is tx-core-only.
- `swetcc-data-bootstrap` is a wiring module. During the scaffold phase its dependencies are implementation details; consumers should depend on stable feature modules directly instead of deep-depending on bootstrap internals.
