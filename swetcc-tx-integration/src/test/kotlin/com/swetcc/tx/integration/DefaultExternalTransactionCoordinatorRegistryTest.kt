package com.swetcc.tx.integration

import com.swetcc.tx.core.TransactionCoordinator
import com.swetcc.tx.core.TransactionScope
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultExternalTransactionCoordinatorRegistryTest {
    @Test
    fun registersAndResolvesProviderByName() {
        val registry: ExternalTransactionCoordinatorRegistry = DefaultExternalTransactionCoordinatorRegistry()
        val provider = testProvider("narayana")

        registry.register(provider)

        assertTrue(registry.contains("narayana"))
        assertSame(provider, registry.get("narayana"))
    }

    @Test
    fun rejectsDuplicateProviderNames() {
        val registry: ExternalTransactionCoordinatorRegistry = DefaultExternalTransactionCoordinatorRegistry()
        registry.register(testProvider("narayana"))

        assertFailsWith<DuplicateExternalTransactionCoordinatorProviderException> {
            registry.register(testProvider("narayana"))
        }
    }

    @Test
    fun reportsMissingProviderNames() {
        val registry: ExternalTransactionCoordinatorRegistry = DefaultExternalTransactionCoordinatorRegistry()

        assertFailsWith<ExternalTransactionCoordinatorProviderNotFoundException> {
            registry.get("seata")
        }
    }

    private fun testProvider(name: String): ExternalTransactionCoordinatorProvider =
        object : ExternalTransactionCoordinatorProvider {
            override val name: String = name

            override fun createCoordinator(properties: Map<String, String>): TransactionCoordinator =
                object : TransactionCoordinator {
                    override fun commit(scope: TransactionScope) {
                    }

                    override fun rollback(scope: TransactionScope) {
                    }
                }
        }
}
