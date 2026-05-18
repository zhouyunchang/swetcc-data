package com.swetcc.tx.integration

public interface ExternalTransactionJdbcConnectionManagerResolverRegistry {
    public fun register(resolver: ExternalTransactionJdbcConnectionManagerResolver)

    public fun get(name: String): ExternalTransactionJdbcConnectionManagerResolver

    public fun contains(name: String): Boolean
}
