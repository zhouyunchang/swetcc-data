package com.swetcc.tx.integration

import com.swetcc.data.core.ResourceManager
import com.swetcc.tx.core.TransactionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultExternalTransactionJdbcConnectionManagerResolverRegistryTest {
    @Test
    fun registersAndResolvesResolverByName() {
        val registry: ExternalTransactionJdbcConnectionManagerResolverRegistry =
            DefaultExternalTransactionJdbcConnectionManagerResolverRegistry()
        val resolver = testResolver("narayana")

        registry.register(resolver)

        assertTrue(registry.contains("narayana"))
        assertSame(resolver, registry.get("narayana"))
    }

    @Test
    fun rejectsDuplicateResolverNames() {
        val registry: ExternalTransactionJdbcConnectionManagerResolverRegistry =
            DefaultExternalTransactionJdbcConnectionManagerResolverRegistry()
        registry.register(testResolver("narayana"))

        assertFailsWith<DuplicateExternalTransactionJdbcConnectionManagerResolverException> {
            registry.register(testResolver("narayana"))
        }
    }

    @Test
    fun reportsMissingResolverNames() {
        val registry: ExternalTransactionJdbcConnectionManagerResolverRegistry =
            DefaultExternalTransactionJdbcConnectionManagerResolverRegistry()

        assertFailsWith<ExternalTransactionJdbcConnectionManagerResolverNotFoundException> {
            registry.get("seata")
        }
    }

    private fun testResolver(name: String): ExternalTransactionJdbcConnectionManagerResolver =
        object : ExternalTransactionJdbcConnectionManagerResolver {
            override val name: String = name

            override fun create(
                resourceManager: ResourceManager,
                transactionManager: TransactionManager,
            ): JdbcConnectionManager {
                error("Not used in registry tests.")
            }
        }
}
