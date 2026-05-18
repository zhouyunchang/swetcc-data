package com.swetcc.tx.core

public class DefaultTransactionCoordinator : TransactionCoordinator {
    public override fun commit(scope: TransactionScope) {
        val participants = scope.participants.ordered()
        val prepared = mutableListOf<TransactionParticipant>()
        val committed = linkedSetOf<TransactionParticipant>()
        var completionError: TransactionCommitException? = null

        for (participant in participants) {
            val failure = captureParticipantFailure(
                scope = scope,
                participant = participant,
                phase = TransactionParticipantPhase.PREPARE,
            ) {
                participant.prepare(scope)
            }
            if (failure != null) {
                completionError = TransactionCommitException(scope.id, failure)
                rollbackAfterCommitFailure(
                    scope = scope,
                    participants = prepared,
                    original = completionError,
                )
                break
            }
            prepared += participant
        }

        if (completionError == null) {
            for (participant in prepared) {
                val failure = captureParticipantFailure(
                    scope = scope,
                    participant = participant,
                    phase = TransactionParticipantPhase.COMMIT,
                ) {
                    participant.commit(scope)
                }
                if (failure != null) {
                    completionError = TransactionCommitException(scope.id, failure)
                    rollbackAfterCommitFailure(
                        scope = scope,
                        participants = prepared.filterNot { it in committed },
                        original = completionError,
                    )
                    break
                }
                committed += participant
            }
        }

        completionError?.let { throw it }
    }

    public override fun rollback(scope: TransactionScope) {
        val participants = scope.participants.ordered()
        val failures = mutableListOf<TransactionParticipantException>()
        participants.forEach { participant ->
            captureParticipantFailure(
                scope = scope,
                participant = participant,
                phase = TransactionParticipantPhase.ROLLBACK,
            ) {
                participant.rollback(scope)
            }?.let { failures += it }
        }
        if (failures.isNotEmpty()) {
            throw TransactionRollbackException(scope.id, failures)
        }
    }

    public override fun close(scope: TransactionScope) {
        val failures = closeAll(scope = scope, participants = scope.participants.ordered())
        if (failures.isNotEmpty()) {
            throw TransactionCloseException(scope.id, failures)
        }
    }

    private fun rollbackAfterCommitFailure(
        scope: TransactionScope,
        participants: List<TransactionParticipant>,
        original: TransactionCommitException,
    ) {
        val rollbackFailures = participants.mapNotNull { participant ->
            captureParticipantFailure(
                scope = scope,
                participant = participant,
                phase = TransactionParticipantPhase.ROLLBACK,
            ) {
                participant.rollback(scope)
            }
        }
        if (rollbackFailures.isNotEmpty()) {
            original.addSuppressed(TransactionRollbackException(scope.id, rollbackFailures))
        }
    }

    private fun closeAll(
        scope: TransactionScope,
        participants: List<TransactionParticipant>,
    ): List<TransactionParticipantException> =
        participants.mapNotNull { participant ->
            captureParticipantFailure(
                scope = scope,
                participant = participant,
                phase = TransactionParticipantPhase.CLOSE,
            ) {
                participant.close(scope)
            }
        }

    private fun List<TransactionParticipant>.ordered(): List<TransactionParticipant> =
        sortedBy { it.order }

    private fun captureParticipantFailure(
        scope: TransactionScope,
        participant: TransactionParticipant,
        phase: TransactionParticipantPhase,
        action: () -> Unit,
    ): TransactionParticipantException? =
        try {
            action()
            null
        } catch (error: Throwable) {
            TransactionParticipantException(
                transactionId = scope.id,
                participantName = participant.name,
                phase = phase,
                cause = error,
            )
        }
}
