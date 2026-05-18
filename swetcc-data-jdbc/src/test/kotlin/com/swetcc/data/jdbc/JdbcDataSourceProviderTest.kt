package com.swetcc.data.jdbc

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.core.ResourceResolveException
import java.io.PrintWriter
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.util.logging.Logger
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertNotSame
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JdbcDataSourceProviderTest {
    @Test
    fun providerResolvesKeyedDataSourceThroughDefaultResourceManager() {
        val key = JdbcDataSourceKey("primary")
        val dataSource = FakeDataSource()
        val manager = DefaultResourceManager()
        manager.register(
            JdbcDataSources.builder()
                .register(key, dataSource)
                .provider(),
        )

        val resource = manager.resolve(key)

        assertTrue(resource is JdbcDataSourceResource)
        assertEquals(key, resource.key)
        assertSame(dataSource, resource.dataSource)
    }

    @Test
    fun resolvingSameKeyUsesDefaultResourceManagerCache() {
        val key = JdbcDataSourceKey("primary")
        val manager = DefaultResourceManager()
        manager.register(
            JdbcDataSources.builder()
                .register(key, FakeDataSource())
                .provider(),
        )

        val first = manager.resolve(key)
        val second = manager.resolve(key)

        assertSame(first, second)
    }

    @Test
    fun publicConstructorSnapshotsInputDataSources() {
        val key = JdbcDataSourceKey("primary")
        val originalDataSource = FakeDataSource()
        val replacementDataSource = FakeDataSource()
        val registrations = mutableMapOf<JdbcDataSourceKey, DataSource>(key to originalDataSource)
        val provider = JdbcDataSourceProvider(registrations)
        registrations[key] = replacementDataSource

        val resource = assertIs<JdbcDataSourceResource>(provider.resolve(key))

        assertSame(originalDataSource, resource.dataSource)
    }

    @Test
    fun closeThenResolveReturnsNewWrapperForSameProviderOwnedDataSourceInstance() {
        val key = JdbcDataSourceKey("primary")
        val dataSource = CloseableDataSource()
        val manager = DefaultResourceManager()
        manager.register(
            JdbcDataSources.builder()
                .register(key, dataSource)
                .provider(),
        )
        val first = assertIs<JdbcDataSourceResource>(manager.resolve(key))

        assertTrue(manager.close(key))
        val second = assertIs<JdbcDataSourceResource>(manager.resolve(key))

        assertEquals(1, dataSource.closeCount)
        assertNotSame(first, second)
        assertSame(dataSource, first.dataSource)
        assertSame(dataSource, second.dataSource)
    }

    @Test
    fun missingKeyGivesClearJdbcResourceError() {
        val missingKey = JdbcDataSourceKey("missing")
        val manager = DefaultResourceManager()
        manager.register(
            JdbcDataSources.builder()
                .register(JdbcDataSourceKey("primary"), FakeDataSource())
                .provider(),
        )

        val error = assertFailsWith<ResourceResolveException> {
            manager.resolve(missingKey)
        }

        assertTrue(error.message.orEmpty().contains("jdbc-data-source"))
        assertTrue(error.message.orEmpty().contains(missingKey.id))
        val cause = assertIs<JdbcDataSourceNotFoundException>(error.cause)
        assertTrue(cause.message.orEmpty().contains("JDBC DataSource"))
        assertTrue(cause.message.orEmpty().contains(missingKey.id))
    }

    @Test
    fun duplicateDataSourceRegistrationIsRejected() {
        val key = JdbcDataSourceKey("primary")

        val error = assertFailsWith<DuplicateJdbcDataSourceRegistrationException> {
            JdbcDataSources.builder()
                .register(key, FakeDataSource())
                .register(key, FakeDataSource())
        }

        assertTrue(error.message.orEmpty().contains("JDBC DataSource"))
        assertTrue(error.message.orEmpty().contains(key.id))
    }

    @Test
    fun resourceCloseClosesAutoCloseableDataSourceOncePerCall() {
        val dataSource = CloseableDataSource()
        val resource = JdbcDataSourceResource(JdbcDataSourceKey("primary"), dataSource)

        resource.close()
        resource.close()

        assertEquals(2, dataSource.closeCount)
    }

    @Test
    fun resourceCloseIsNoOpForNonCloseableDataSource() {
        val dataSource = FakeDataSource()
        val resource = JdbcDataSourceResource(JdbcDataSourceKey("primary"), dataSource)

        resource.close()

        assertFalse(dataSource is AutoCloseable)
    }

    @Test
    fun resourceCloseFailureIsSurfacedClearly() {
        val key = JdbcDataSourceKey("primary")
        val failure = IllegalStateException("close failed")
        val resource = JdbcDataSourceResource(key, FailingCloseableDataSource(failure))

        val error = assertFailsWith<JdbcDataSourceCloseException> {
            resource.close()
        }

        assertSame(failure, error.cause)
        assertTrue(error.message.orEmpty().contains("JDBC DataSource"))
        assertTrue(error.message.orEmpty().contains(key.id))
    }

    @Test
    fun jdbcModuleStaysFocusedOnDataSourceResources() {
        val blocked = listOf(
            token("my", "batis"),
            token("hiber", "nate"),
            token("ma", "pping"),
            token("ma", "pper"),
            token("ses", "sion"),
            token("t", "x"),
        )
        val findings = sourceRoots()
            .flatMap { root -> kotlinFiles(root) }
            .flatMap { path ->
                val source = Files.readString(path).lowercase()
                blocked.filter { source.contains(it) }.map { "${path.fileName}: $it" }
            }

        assertTrue(findings.isEmpty(), findings.joinToString(separator = "\n"))
    }

    private open class FakeDataSource : DataSource {
        override fun getConnection(): Connection = unsupported()

        override fun getConnection(username: String?, password: String?): Connection = unsupported()

        override fun getLogWriter(): PrintWriter? = null

        override fun setLogWriter(out: PrintWriter?) = Unit

        override fun setLoginTimeout(seconds: Int) = Unit

        override fun getLoginTimeout(): Int = 0

        override fun getParentLogger(): Logger = Logger.getGlobal()

        override fun <T : Any?> unwrap(iface: Class<T>?): T = unsupported()

        override fun isWrapperFor(iface: Class<*>?): Boolean = false

        private fun unsupported(): Nothing = throw UnsupportedOperationException("connection access is not needed")
    }

    private class CloseableDataSource : FakeDataSource(), AutoCloseable {
        var closeCount: Int = 0
            private set

        override fun close() {
            closeCount += 1
        }
    }

    private class FailingCloseableDataSource(
        private val failure: RuntimeException,
    ) : FakeDataSource(), AutoCloseable {
        override fun close() {
            throw failure
        }
    }

    private fun sourceRoots(): List<Path> {
        val moduleRoot = Path.of("swetcc-data-jdbc")
            .takeIf { Files.exists(it) }
            ?: Path.of("").toAbsolutePath()
        return listOf(
            moduleRoot.resolve("src/main/kotlin"),
            moduleRoot.resolve("src/test/kotlin"),
        )
    }

    private fun kotlinFiles(root: Path): List<Path> {
        if (!Files.exists(root)) {
            return emptyList()
        }

        val stream = Files.walk(root)
        try {
            return stream.iterator().asSequence()
                .filter { Files.isRegularFile(it) }
                .filter { it.toString().endsWith(".kt") }
                .toList()
        } finally {
            stream.close()
        }
    }

    private fun token(first: String, second: String): String = first + second
}
