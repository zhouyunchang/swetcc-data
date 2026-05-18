package com.swetcc.tx.narayana

import com.swetcc.tx.core.TransactionCoordinator
import com.swetcc.tx.core.TransactionScope
import com.swetcc.tx.core.TransactionStatus
import jakarta.transaction.Status
import kotlin.test.Test
import kotlin.test.assertEquals

class NarayanaTransactionCoordinatorTest {
    @Test
    fun beginsDriverAndCommitsDelegateBeforeDriverCommit() {
        val events = mutableListOf<String>()
        val driver = RecordingNarayanaTransactionDriver(events)
        val coordinator = NarayanaTransactionCoordinator(
            delegate = RecordingCoordinator(events),
            driver = driver,
            timeoutSeconds = 30,
        )

        coordinator.commit(TestScope("tx-commit"))

        assertEquals(
            listOf(
                "driver.begin:30",
                "delegate.commit:tx-commit",
                "driver.commit",
            ),
            events,
        )
    }

    @Test
    fun rollsBackDriverAfterDelegateRollbackWhenDriverIsActive() {
        val events = mutableListOf<String>()
        val driver = RecordingNarayanaTransactionDriver(events)
        val coordinator = NarayanaTransactionCoordinator(
            delegate = RecordingCoordinator(events),
            driver = driver,
        )

        coordinator.rollback(TestScope("tx-rollback"))

        assertEquals(
            listOf(
                "driver.begin:null",
                "delegate.rollback:tx-rollback",
                "driver.rollback",
            ),
            events,
        )
    }

    private class RecordingCoordinator(
        private val events: MutableList<String>,
    ) : TransactionCoordinator {
        override fun commit(scope: TransactionScope) {
            events += "delegate.commit:${scope.id}"
        }

        override fun rollback(scope: TransactionScope) {
            events += "delegate.rollback:${scope.id}"
        }
    }

    private class TestScope(
        override val id: String,
    ) : TransactionScope {
        override val status: TransactionStatus = TransactionStatus.ACTIVE
        override val rollbackOnly: Boolean = false
        override val attributes: MutableMap<String, Any?> = linkedMapOf()
        override val participants = emptyList<com.swetcc.tx.core.TransactionParticipant>()

        override fun register(participant: com.swetcc.tx.core.TransactionParticipant) {
        }

        override fun setRollbackOnly(reason: String?) {
        }
    }
}
