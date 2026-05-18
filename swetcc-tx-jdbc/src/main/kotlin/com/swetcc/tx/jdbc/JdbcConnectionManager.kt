package com.swetcc.tx.jdbc

import com.swetcc.data.core.ResourceKey
import java.sql.Connection

public interface JdbcConnectionManager {
    public fun getConnection(
        key: ResourceKey,
        participantOrder: Int? = null,
    ): Connection
}
