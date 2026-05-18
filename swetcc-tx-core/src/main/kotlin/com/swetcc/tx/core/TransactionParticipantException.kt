package com.swetcc.tx.core

public class TransactionParticipantException(
    public val transactionId: String,
    public val participantName: String,
    public val phase: TransactionParticipantPhase,
    cause: Throwable,
) : TransactionException(
    message = "Transaction '$transactionId' participant '$participantName' failed during $phase.",
    cause = cause,
)
