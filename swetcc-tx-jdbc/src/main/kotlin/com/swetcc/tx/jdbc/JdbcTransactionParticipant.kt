package com.swetcc.tx.jdbc

import com.swetcc.data.core.ResourceKey
import com.swetcc.tx.core.TransactionParticipant
import com.swetcc.tx.core.TransactionScope
import java.sql.Connection

internal class JdbcTransactionParticipant(
    private val key: ResourceKey,
    private val connection: Connection,
    override val order: Int,
) : TransactionParticipant {
    override val name: String = "jdbc:${key.id}"

    override fun commit(scope: TransactionScope) {
        connection.commit()
    }

    override fun rollback(scope: TransactionScope) {
        connection.rollback()
    }

    override fun close(scope: TransactionScope) {
        connection.close()
    }
}
