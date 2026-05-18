plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))
    api(project(":swetcc-tx-core"))
    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}

dependencies {
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-data-jdbc"))
}
