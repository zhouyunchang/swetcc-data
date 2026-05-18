plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))
}
