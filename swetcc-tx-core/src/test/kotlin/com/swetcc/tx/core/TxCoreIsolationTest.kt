package com.swetcc.tx.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertFalse

class TxCoreIsolationTest {
    @Test
    fun txCoreSourcesAndTestsDoNotImportPlatformConcepts() {
        val coreDir = currentCoreDir()
        val checkedRoots = listOf(
            coreDir.resolve("src/main/kotlin"),
            coreDir.resolve("src/test/kotlin"),
        )
        val checkedFiles = checkedRoots.flatMap { root ->
            if (Files.exists(root)) {
                Files.walk(root).use { stream ->
                    stream.filter { Files.isRegularFile(it) && it.name.endsWith(".kt") }.toList()
                }
            } else {
                emptyList()
            }
        }
        val forbiddenTerms = listOf(
            "datasource",
            "hibernate",
            "jdbc",
            "mapping",
            "mybatis",
            "narayana",
            "session",
        )

        val matches = checkedFiles.flatMap { file ->
            val imports = file.readText()
                .lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("import ") }
                .joinToString(separator = System.lineSeparator())
                .lowercase()
            forbiddenTerms
                .filter { term -> imports.contains(term) }
                .map { term -> "${coreDir.relativize(file)} imports $term" }
        }

        assertFalse(matches.isNotEmpty(), matches.joinToString(separator = System.lineSeparator()))
    }

    private fun currentCoreDir(): Path {
        val currentDir = Path.of("").toAbsolutePath()
        return if (currentDir.name == "swetcc-tx-core") {
            currentDir
        } else {
            currentDir.resolve("swetcc-tx-core")
        }
    }
}
