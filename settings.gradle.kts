pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "swetcc-data"

include(":swetcc-data-core")
include(":swetcc-data-jdbc")
include(":swetcc-tx-core")
include(":swetcc-tx-jdbc")
include(":swetcc-tx-integration")
include(":swetcc-tx-narayana")
include(":swetcc-data-mybatis")
include(":swetcc-data-hibernate-core")
include(":swetcc-data-hibernate-tx")
include(":swetcc-data-hibernate")
include(":swetcc-data-bootstrap")
