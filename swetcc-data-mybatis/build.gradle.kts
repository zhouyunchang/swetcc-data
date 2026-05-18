plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-tx-jdbc"))

    api("org.mybatis:mybatis:3.5.19")
    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}
