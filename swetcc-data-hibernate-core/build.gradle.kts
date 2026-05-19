plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    api(project(":swetcc-data-core"))
    api(project(":swetcc-data-jdbc"))

    api("org.hibernate.orm:hibernate-core:7.2.6.Final")
    testImplementation("com.h2database:h2:2.2.224")
    testImplementation(kotlin("test-junit5"))
}

tasks.test {
    useJUnitPlatform()
}
