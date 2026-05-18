plugins {
    kotlin("jvm")
    `java-library`
}

dependencies {
    implementation(project(":swetcc-data-core"))
    implementation(project(":swetcc-data-jdbc"))
    implementation(project(":swetcc-tx-core"))
    implementation(project(":swetcc-tx-jdbc"))
    implementation(project(":swetcc-tx-integration"))
    implementation(project(":swetcc-tx-narayana"))
    implementation(project(":swetcc-data-mybatis"))
    implementation(project(":swetcc-data-hibernate-core"))
    implementation(project(":swetcc-data-hibernate-tx"))
    implementation(project(":swetcc-data-hibernate"))
}
