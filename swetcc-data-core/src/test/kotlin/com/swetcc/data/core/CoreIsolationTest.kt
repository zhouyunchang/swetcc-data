package com.swetcc.data.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertFalse

class CoreIsolationTest {
    @Test
    fun coreMainSourceImportsStayPlatformAgnostic() {
        val coreDir = currentCoreDir()
        val checkedFiles = Files.walk(coreDir.resolve("src/main/kotlin")).use { stream ->
            stream.filter { Files.isRegularFile(it) && it.name.endsWith(".kt") }.toList()
        }
        val forbiddenTerms = listOf(
            charArrayOf('j', 'd', 'b', 'c').concatToString(),
            charArrayOf('m', 'y', 'b', 'a', 't', 'i', 's').concatToString(),
            charArrayOf('h', 'i', 'b', 'e', 'r', 'n', 'a', 't', 'e').concatToString(),
            charArrayOf('t', 'x').concatToString(),
            charArrayOf('s', 'e', 's', 's', 'i', 'o', 'n').concatToString(),
        )

        val matches = checkedFiles.flatMap { file ->
            val text = file.readText()
                .lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("import ") }
                .joinToString(separator = System.lineSeparator())
                .lowercase()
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
