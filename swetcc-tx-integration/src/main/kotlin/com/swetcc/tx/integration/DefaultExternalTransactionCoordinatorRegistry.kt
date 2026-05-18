package com.swetcc.tx.integration

import java.util.concurrent.ConcurrentHashMap

public class DefaultExternalTransactionCoordinatorRegistry : ExternalTransactionCoordinatorRegistry {
    private val providers: MutableMap<String, ExternalTransactionCoordinatorProvider> = ConcurrentHashMap()

    public override fun register(provider: ExternalTransactionCoordinatorProvider) {
        val previous = providers.putIfAbsent(provider.name, provider)
        if (previous != null) {
            throw DuplicateExternalTransactionCoordinatorProviderException(provider.name)
        }
    }

    public override fun get(name: String): ExternalTransactionCoordinatorProvider =
        providers[name] ?: throw ExternalTransactionCoordinatorProviderNotFoundException(name)

    public override fun contains(name: String): Boolean =
        providers.containsKey(name)
}
