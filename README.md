# SWETCC Data Platform

This repository is an independent Gradle multi-module scaffold for the next-generation SWETCC data and transaction platform. It does not depend on the existing SWETCC monorepo layout and is intended to evolve data/resource, transaction, and mapping integrations separately.

## Module Map

| Module | Purpose |
| --- | --- |
| `swetcc-data-core` | Pure resource registration and resolution model. No JDBC, mapping, transaction, or session concepts. |
| `swetcc-data-jdbc` | JDBC resource adapters built on top of `swetcc-data-core`. |
| `swetcc-tx-core` | Core transaction abstractions. |
| `swetcc-tx-jdbc` | JDBC transaction integration over `swetcc-tx-core` and `swetcc-data-jdbc`. |
| `swetcc-tx-integration` | Cross-cutting transaction integration layer. |
| `swetcc-tx-narayana` | Narayana-backed transaction integration. |
| `swetcc-data-mybatis` | MyBatis mapping integration. |
| `swetcc-data-hibernate-core` | Hibernate resource/session integration foundations. |
| `swetcc-data-hibernate-tx` | Hibernate transaction integration. |
| `swetcc-data-hibernate` | Public Hibernate composition module. |
| `swetcc-data-bootstrap` | Bootstrap/composition module for wiring public feature modules together. |

## Design Constraint

Data/resource registration is independent from mapping registration. Mapping managers such as MyBatis or Hibernate integration components must not select data sources themselves; they consume already-resolved resources through the appropriate data and transaction integration layers.
