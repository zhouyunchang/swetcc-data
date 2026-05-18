package com.swetcc.tx.core

public interface TransactionScope {
    public val id: String

    public val status: TransactionStatus

    public val active: Boolean
        get() = status == TransactionStatus.ACTIVE

    public val rollbackOnly: Boolean

    public val attributes: MutableMap<String, Any?>

    public val participants: List<TransactionParticipant>

    public fun register(participant: TransactionParticipant)

    public fun setRollbackOnly(reason: String? = null)
}
