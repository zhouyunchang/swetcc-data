package com.swetcc.tx.integration

import java.util.concurrent.ConcurrentHashMap

public class DefaultExternalTransactionJdbcConnectionManagerResolverRegistry :
    ExternalTransactionJdbcConnectionManagerResolverRegistry {
    private val resolvers: MutableMap<String, ExternalTransactionJdbcConnectionManagerResolver> = ConcurrentHashMap()

    public override fun register(resolver: ExternalTransactionJdbcConnectionManagerResolver) {
        val previous = resolvers.putIfAbsent(resolver.name, resolver)
        if (previous != null) {
            throw DuplicateExternalTransactionJdbcConnectionManagerResolverException(resolver.name)
        }
    }

    public override fun get(name: String): ExternalTransactionJdbcConnectionManagerResolver =
        resolvers[name] ?: throw ExternalTransactionJdbcConnectionManagerResolverNotFoundException(name)

    public override fun contains(name: String): Boolean =
        resolvers.containsKey(name)
}
