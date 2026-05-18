plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-tx-integration"))
    api(project(":swetcc-data-jdbc"))
}
