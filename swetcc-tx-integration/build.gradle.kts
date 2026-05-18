plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-tx-core"))
    // This cross-cutting integration layer currently owns the JDBC manager
    // resolver registration point. Future non-JDBC integrations can extend or
    // split this composition surface without making the module tx-core-only.
    api(project(":swetcc-tx-jdbc"))
}
