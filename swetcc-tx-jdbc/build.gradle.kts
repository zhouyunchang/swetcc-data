plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-data-jdbc"))
}
