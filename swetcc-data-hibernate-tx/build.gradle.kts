plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-hibernate-core"))
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-tx-jdbc"))
}
