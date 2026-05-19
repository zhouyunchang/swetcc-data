plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-tx-jdbc"))
    api(project(":swetcc-tx-integration"))
    api(project(":swetcc-tx-narayana"))
    api(project(":swetcc-data-mybatis"))
    api(project(":swetcc-data-hibernate-core"))
    api(project(":swetcc-data-hibernate-tx"))
    api(project(":swetcc-data-hibernate"))

    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}
