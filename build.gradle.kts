import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    kotlin("jvm") version "2.3.10" apply false
}

val swetccJavaVersion = providers.gradleProperty("swetccJavaVersion")
    .map { it.toInt() }
    .get()

allprojects {
    group = "com.swetcc.data"
    version = "0.1.0-SNAPSHOT"
}

subprojects {
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(swetccJavaVersion))
            }
        }

        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(swetccJavaVersion)
        }
    }
}
