package com.swetcc.data.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertFalse

class CoreIsolationTest {
    @Test
    fun coreSourceAndTestsStayPlatformAgnostic() {
        val coreDir = currentCoreDir()
        val checkedFiles = sequenceOf(
            coreDir.resolve("build.gradle.kts"),
            coreDir.resolve("src/main/kotlin"),
            coreDir.resolve("src/test/kotlin"),
        ).flatMap { path ->
            if (path.isRegularFile()) {
                sequenceOf(path)
            } else {
                Files.walk(path).use { stream ->
                    stream.filter { it.isRegularFile() && it.name.endsWith(".kt") }.toList().asSequence()
                }
            }
        }.toList()
        val forbiddenTerms = listOf(
            charArrayOf('j', 'd', 'b', 'c').concatToString(),
            charArrayOf('m', 'y', 'b', 'a', 't', 'i', 's').concatToString(),
            charArrayOf('h', 'i', 'b', 'e', 'r', 'n', 'a', 't', 'e').concatToString(),
            charArrayOf('t', 'x').concatToString(),
            charArrayOf('s', 'e', 's', 's', 'i', 'o', 'n').concatToString(),
        )

        val matches = checkedFiles.flatMap { file ->
            val text = file.readText().lowercase()
            forbiddenTerms
                .filter { term -> text.contains(term) }
                .map { term -> "${coreDir.relativize(file)} contains $term" }
        }

        assertFalse(matches.isNotEmpty(), matches.joinToString(separator = System.lineSeparator()))
    }

    private fun currentCoreDir(): Path {
        val currentDir = Path.of("").toAbsolutePath()
        return if (currentDir.name == "swetcc-data-core") {
            currentDir
        } else {
            currentDir.resolve("swetcc-data-core")
        }
    }
}
