package com.swetcc.tx.core

public class TransactionCommitException(
    transactionId: String,
    failure: TransactionParticipantException,
) : TransactionException(
    message = "Transaction '$transactionId' commit failed during ${failure.phase} for participant '${failure.participantName}'.",
    cause = failure,
)
