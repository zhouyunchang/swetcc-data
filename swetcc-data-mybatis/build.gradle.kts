plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-tx-jdbc"))
}
