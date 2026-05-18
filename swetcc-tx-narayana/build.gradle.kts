plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-tx-integration"))
    api(project(":swetcc-data-jdbc"))
    api(project(":swetcc-tx-core"))
    api(project(":swetcc-tx-jdbc"))
    implementation("jakarta.transaction:jakarta.transaction-api:2.0.1")
    implementation("org.jboss.narayana.jta:narayana-jta:7.3.3.Final")
    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}
