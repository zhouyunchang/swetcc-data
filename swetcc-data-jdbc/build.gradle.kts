plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))

    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}
