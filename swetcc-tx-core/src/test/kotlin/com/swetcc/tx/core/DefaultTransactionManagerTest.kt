package com.swetcc.tx.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultTransactionManagerTest {
    @Test
    fun successfulTransactionCommitsParticipantsInDeterministicOrder() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-1" })

        manager.transaction {
            register(RecordingParticipant(name = "second", order = 20, events = events))
            register(RecordingParticipant(name = "first", order = 10, events = events))
        }

        assertEquals(
            listOf(
                "first.prepare:tx-1",
                "second.prepare:tx-1",
                "first.commit:tx-1",
                "second.commit:tx-1",
                "first.close:tx-1",
                "second.close:tx-1",
            ),
            events,
        )
    }

    @Test
    fun exceptionInBlockRollsBackParticipantsAndRethrowsOriginal() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-2" })
        val failure = IllegalStateException("block failed")

        val thrown = assertFailsWith<IllegalStateException> {
            manager.transaction {
                register(RecordingParticipant(name = "second", order = 20, events = events))
                register(RecordingParticipant(name = "first", order = 10, events = events))
                throw failure
            }
        }

        assertSame(failure, thrown)
        assertEquals(
            listOf(
                "first.rollback:tx-2",
                "second.rollback:tx-2",
                "first.close:tx-2",
                "second.close:tx-2",
            ),
            events,
        )
    }

    @Test
    fun rollbackOnlyMarksScopeAndCausesRollbackInsteadOfCommit() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-3" })

        val error = assertFailsWith<RollbackOnlyTransactionException> {
            manager.transaction {
                register(RecordingParticipant(name = "participant", order = 0, events = events))
                setRollbackOnly("validation failed")

                assertTrue(rollbackOnly)
            }
        }

        assertTrue(error.message.orEmpty().contains("tx-3"))
        assertTrue(error.message.orEmpty().contains("validation failed"))
        assertEquals(
            listOf(
                "participant.rollback:tx-3",
                "participant.close:tx-3",
            ),
            events,
        )
    }

    @Test
    fun rollbackAttemptsAllParticipantsAndAggregatesFailures() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-4" })
        val blockFailure = IllegalStateException("block failed")
        val firstRollbackFailure = IllegalStateException("first rollback failed")
        val secondRollbackFailure = IllegalArgumentException("second rollback failed")

        val thrown = assertFailsWith<IllegalStateException> {
            manager.transaction {
                register(
                    RecordingParticipant(
                        name = "first",
                        order = 10,
                        events = events,
                        rollbackFailure = firstRollbackFailure,
                    ),
                )
                register(
                    RecordingParticipant(
                        name = "second",
                        order = 20,
                        events = events,
                        rollbackFailure = secondRollbackFailure,
                    ),
                )
                register(RecordingParticipant(name = "third", order = 30, events = events))
                throw blockFailure
            }
        }

        assertSame(blockFailure, thrown)
        assertEquals(
            listOf(
                "first.rollback:tx-4",
                "second.rollback:tx-4",
                "third.rollback:tx-4",
                "first.close:tx-4",
                "second.close:tx-4",
                "third.close:tx-4",
            ),
            events,
        )
        val rollbackError = thrown.suppressed.single()
        assertTrue(rollbackError is TransactionRollbackException)
        assertEquals(
            listOf(firstRollbackFailure, secondRollbackFailure),
            rollbackError.suppressed.map { (it as TransactionParticipantException).cause },
        )
    }

    @Test
    fun participantCommitFailureRollsBackUncommittedParticipantsAndClosesAll() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-5" })
        val commitFailure = IllegalStateException("second commit failed")

        val error = assertFailsWith<TransactionCommitException> {
            manager.transaction {
                register(RecordingParticipant(name = "first", order = 10, events = events))
                register(
                    RecordingParticipant(
                        name = "second",
                        order = 20,
                        events = events,
                        commitFailure = commitFailure,
                    ),
                )
                register(RecordingParticipant(name = "third", order = 30, events = events))
            }
        }

        val participantError = error.cause as TransactionParticipantException
        assertSame(commitFailure, participantError.cause)
        assertEquals(TransactionParticipantPhase.COMMIT, participantError.phase)
        assertEquals(
            listOf(
                "first.prepare:tx-5",
                "second.prepare:tx-5",
                "third.prepare:tx-5",
                "first.commit:tx-5",
                "second.commit:tx-5",
                "second.rollback:tx-5",
                "third.rollback:tx-5",
                "first.close:tx-5",
                "second.close:tx-5",
                "third.close:tx-5",
            ),
            events,
        )
    }

    @Test
    fun participantPrepareFailureRollsBackPreparedParticipantsAndClosesAll() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-prepare" })
        val prepareFailure = IllegalStateException("second prepare failed")

        val error = assertFailsWith<TransactionCommitException> {
            manager.transaction {
                register(RecordingParticipant(name = "first", order = 10, events = events))
                register(
                    RecordingParticipant(
                        name = "second",
                        order = 20,
                        events = events,
                        prepareFailure = prepareFailure,
                    ),
                )
                register(RecordingParticipant(name = "third", order = 30, events = events))
            }
        }

        val participantError = error.cause as TransactionParticipantException
        assertSame(prepareFailure, participantError.cause)
        assertEquals(TransactionParticipantPhase.PREPARE, participantError.phase)
        assertEquals(
            listOf(
                "first.prepare:tx-prepare",
                "second.prepare:tx-prepare",
                "first.rollback:tx-prepare",
                "first.close:tx-prepare",
                "second.close:tx-prepare",
                "third.close:tx-prepare",
            ),
            events,
        )
    }

    @Test
    fun nestedTransactionReusesOuterScopeAndCommitsOnlyAtOuterBoundary() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-6" })
        var outerScope: TransactionScope? = null

        manager.transaction {
            outerScope = this
            register(RecordingParticipant(name = "outer", order = 10, events = events))

            val nestedResult = manager.transaction {
                assertSame(outerScope, this)
                register(RecordingParticipant(name = "nested", order = 20, events = events))
                "nested-result"
            }

            assertEquals("nested-result", nestedResult)
            assertEquals(emptyList(), events)
        }

        assertEquals(
            listOf(
                "outer.prepare:tx-6",
                "nested.prepare:tx-6",
                "outer.commit:tx-6",
                "nested.commit:tx-6",
                "outer.close:tx-6",
                "nested.close:tx-6",
            ),
            events,
        )
    }

    @Test
    fun requiresNewCreatesDistinctScopeAndRestoresOuterScopeResources() {
        val manager = DefaultTransactionManager(idGenerator = incrementalIds("tx-outer", "tx-inner"))

        manager.transaction {
            val outerScope = this
            val outerResources = this as TransactionResourceScope
            outerResources.bindResource("resource", "outer")

            manager.transaction(TransactionPropagation.REQUIRES_NEW) {
                assertNotSame(outerScope, this)
                assertSame(this, manager.current())

                val innerResources = this as TransactionResourceScope
                assertNull(innerResources.getResource("resource"))
                innerResources.bindResource("resource", "inner")
                assertEquals("inner", innerResources.getResource("resource"))
            }

            assertSame(outerScope, manager.current())
            assertEquals("outer", outerResources.getResource("resource"))
        }

        assertNull(manager.currentOrNull())
    }

    @Test
    fun supportsRunsWithoutBindingCurrentScopeWhenNoTransactionExists() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-unused" })

        val result = manager.transaction(TransactionPropagation.SUPPORTS) {
            assertTrue(!active)
            assertEquals(TransactionStatus.NONE, status)
            assertNull(manager.currentOrNull())

            "non-transactional"
        }

        assertEquals("non-transactional", result)
        assertNull(manager.currentOrNull())
    }

    @Test
    fun supportsReusesCurrentScopeWhenTransactionExists() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-supports" })

        manager.transaction {
            val outerScope = this

            manager.transaction(TransactionPropagation.SUPPORTS) {
                assertSame(outerScope, this)
                assertSame(outerScope, manager.current())
            }
        }
    }

    @Test
    fun mandatoryRequiresExistingTransaction() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-unused" })

        assertFailsWith<NoExistingTransactionException> {
            manager.transaction(TransactionPropagation.MANDATORY) {
            }
        }
    }

    @Test
    fun neverRejectsExistingTransactionButAllowsNonTransactionalWork() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-never" })

        val result = manager.transaction(TransactionPropagation.NEVER) {
            assertTrue(!active)
            assertNull(manager.currentOrNull())

            "outside"
        }

        assertEquals("outside", result)
        manager.transaction {
            assertFailsWith<ExistingTransactionForbiddenException> {
                manager.transaction(TransactionPropagation.NEVER) {
                }
            }
        }
    }

    @Test
    fun notSupportedSuspendsCurrentScopeAndRestoresItAfterward() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-not-supported" })

        manager.transaction {
            val outerScope = this
            val result = manager.transaction(TransactionPropagation.NOT_SUPPORTED) {
                assertTrue(!active)
                assertNull(manager.currentOrNull())

                "outside"
            }

            assertEquals("outside", result)
            assertSame(outerScope, manager.current())
        }
    }

    @Test
    fun suspendTransactionKeepsCurrentScopeAcrossCoroutineDispatch() = runBlocking {
        val manager = DefaultTransactionManager(idGenerator = { "tx-coroutine" })

        manager.inTransaction {
            val scope = this

            withContext(Dispatchers.Default) {
                assertSame(scope, manager.currentOrNull())
            }
        }

        assertNull(manager.currentOrNull())
    }

    @Test
    fun transactionResourceScopeBindsAndUnbindsResources() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-resource" })

        manager.transaction {
            val resources = this as TransactionResourceScope

            resources.bindResource("resource", "bound")

            assertTrue(resources.hasResource("resource"))
            assertEquals("bound", resources.getResource("resource"))
            assertEquals("bound", resources.unbindResource("resource"))
            assertTrue(!resources.hasResource("resource"))
        }
    }

    @Test
    fun commitSynchronizationsRunBeforeParticipantsAreClosed() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-sync-commit" })

        manager.transaction {
            register(RecordingParticipant(name = "participant", order = 0, events = events))
            val synchronizations = this as TransactionSynchronizationScope
            synchronizations.registerSynchronization(object : TransactionSynchronization {
                override fun beforeCommit(scope: TransactionScope) {
                    events += "sync.before:${scope.id}"
                }

                override fun afterCommit(scope: TransactionScope) {
                    events += "sync.afterCommit:${scope.id}"
                }

                override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
                    events += "sync.afterCompletion:${scope.id}:$status"
                }
            })
        }

        assertEquals(
            listOf(
                "sync.before:tx-sync-commit",
                "participant.prepare:tx-sync-commit",
                "participant.commit:tx-sync-commit",
                "sync.afterCommit:tx-sync-commit",
                "sync.afterCompletion:tx-sync-commit:COMMITTED",
                "participant.close:tx-sync-commit",
            ),
            events,
        )
    }

    @Test
    fun afterCompletionCanUnbindResourcesBeforeParticipantsAreClosed() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-sync-cleanup" })

        manager.transaction {
            register(RecordingParticipant(name = "participant", order = 0, events = events))
            val resources = this as TransactionResourceScope
            val synchronizations = this as TransactionSynchronizationScope

            resources.bindResource("session", "session-holder")
            synchronizations.registerSynchronization(object : TransactionSynchronization {
                override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
                    events += "sync.cleanup:${resources.unbindResource("session")}:$status"
                }
            })
        }

        assertEquals(
            listOf(
                "participant.prepare:tx-sync-cleanup",
                "participant.commit:tx-sync-cleanup",
                "sync.cleanup:session-holder:COMMITTED",
                "participant.close:tx-sync-cleanup",
            ),
            events,
        )
    }

    @Test
    fun rollbackSynchronizationsRunInReverseOrderBeforeParticipantsAreClosed() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-sync-rollback" })

        assertFailsWith<IllegalStateException> {
            manager.transaction {
                register(RecordingParticipant(name = "participant", order = 0, events = events))
                val synchronizations = this as TransactionSynchronizationScope
                synchronizations.registerSynchronization(object : TransactionSynchronization {
                    override fun afterRollback(scope: TransactionScope) {
                        events += "sync.rollback.1:${scope.id}"
                    }

                    override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
                        events += "sync.complete.1:${scope.id}:$status"
                    }
                })
                synchronizations.registerSynchronization(object : TransactionSynchronization {
                    override fun afterRollback(scope: TransactionScope) {
                        events += "sync.rollback.2:${scope.id}"
                    }

                    override fun afterCompletion(scope: TransactionScope, status: TransactionStatus) {
                        events += "sync.complete.2:${scope.id}:$status"
                    }
                })

                throw IllegalStateException("block failed")
            }
        }

        assertEquals(
            listOf(
                "participant.rollback:tx-sync-rollback",
                "sync.rollback.2:tx-sync-rollback",
                "sync.rollback.1:tx-sync-rollback",
                "sync.complete.2:tx-sync-rollback:ROLLED_BACK",
                "sync.complete.1:tx-sync-rollback:ROLLED_BACK",
                "participant.close:tx-sync-rollback",
            ),
            events,
        )
    }

    @Test
    fun noActiveTransactionAccessFailsClearly() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-7" })

        val error = assertFailsWith<NoActiveTransactionException> {
            manager.current()
        }

        assertTrue(error.message.orEmpty().contains("No active transaction"))
        manager.transaction {
            assertSame(this, manager.current())
        }
    }

    @Test
    fun observerReceivesBeginCommitRollbackAndFailureEvents() {
        val events = mutableListOf<String>()
        val ids = ArrayDeque(listOf("tx-8", "tx-9"))
        val observer = object : TransactionObserver {
            override fun transactionBegan(scope: TransactionScope) {
                events += "begin:${scope.id}:${scope.status}"
            }

            override fun transactionCommitted(scope: TransactionScope) {
                events += "commit:${scope.id}:${scope.status}"
            }

            override fun transactionRolledBack(scope: TransactionScope) {
                events += "rollback:${scope.id}:${scope.status}"
            }

            override fun transactionFailed(scope: TransactionScope, error: Throwable) {
                events += "failure:${scope.id}:${scope.status}:${error::class.simpleName}"
            }
        }
        val manager = DefaultTransactionManager(
            idGenerator = { ids.removeFirst() },
            observers = listOf(observer),
        )
        val failure = IllegalStateException("block failed")

        manager.transaction {
        }
        assertFailsWith<IllegalStateException> {
            manager.transaction {
                throw failure
            }
        }

        assertEquals(
            listOf(
                "begin:tx-8:ACTIVE",
                "commit:tx-8:COMMITTED",
                "begin:tx-9:ACTIVE",
                "rollback:tx-9:ROLLED_BACK",
                "failure:tx-9:ROLLED_BACK:IllegalStateException",
            ),
            events,
        )
    }

    @Test
    fun observerFailuresDoNotAffectTransactionOutcomeOrOtherObservers() {
        val events = mutableListOf<String>()
        val throwingObserver = object : TransactionObserver {
            override fun transactionBegan(scope: TransactionScope) {
                events += "throw.begin:${scope.id}"
                throw IllegalStateException("begin observer failed")
            }

            override fun transactionCommitted(scope: TransactionScope) {
                events += "throw.commit:${scope.id}"
                throw IllegalStateException("commit observer failed")
            }
        }
        val recordingObserver = object : TransactionObserver {
            override fun transactionBegan(scope: TransactionScope) {
                events += "record.begin:${scope.id}"
            }

            override fun transactionCommitted(scope: TransactionScope) {
                events += "record.commit:${scope.id}"
            }
        }
        val manager = DefaultTransactionManager(
            idGenerator = { "tx-observer" },
            observers = listOf(throwingObserver, recordingObserver),
        )

        manager.transaction {
            register(RecordingParticipant(name = "participant", order = 0, events = events))
        }

        assertEquals(
            listOf(
                "throw.begin:tx-observer",
                "record.begin:tx-observer",
                "participant.prepare:tx-observer",
                "participant.commit:tx-observer",
                "participant.close:tx-observer",
                "throw.commit:tx-observer",
                "record.commit:tx-observer",
            ),
            events,
        )
        assertEquals(null, manager.currentOrNull())
    }

    @Test
    fun transactionManagerUsesConfiguredCoordinatorAtOuterBoundary() {
        val events = mutableListOf<String>()
        val coordinator = object : TransactionCoordinator {
            override fun commit(scope: TransactionScope) {
                events += "commit:${scope.id}:${scope.participants.joinToString { it.name }}"
            }

            override fun rollback(scope: TransactionScope) {
                events += "rollback:${scope.id}:${scope.participants.joinToString { it.name }}"
            }
        }
        val manager = DefaultTransactionManager(
            idGenerator = { "tx-10" },
            coordinator = coordinator,
        )

        manager.transaction {
            register(RecordingParticipant(name = "participant", order = 0, events = events))
        }

        assertEquals(listOf("commit:tx-10:participant"), events)
    }

    @Test
    fun transactionManagerCreatesCoordinatorForEachNewTransactionScope() {
        val events = mutableListOf<String>()
        var created = 0
        val manager = DefaultTransactionManager(
            idGenerator = incrementalIds("tx-factory-1", "tx-factory-2"),
            coordinatorFactory = TransactionCoordinatorFactory {
                created += 1
                val coordinatorIndex = created
                object : TransactionCoordinator {
                    override fun commit(scope: TransactionScope) {
                        events += "coordinator-$coordinatorIndex.commit:${scope.id}"
                    }

                    override fun rollback(scope: TransactionScope) {
                        events += "coordinator-$coordinatorIndex.rollback:${scope.id}"
                    }
                }
            },
        )

        manager.transaction {
        }
        manager.transaction {
        }

        assertEquals(2, created)
        assertEquals(
            listOf(
                "coordinator-1.commit:tx-factory-1",
                "coordinator-2.commit:tx-factory-2",
            ),
            events,
        )
    }

    @Test
    fun transactionScopeCarriesAttributesAcrossNestedWork() {
        val manager = DefaultTransactionManager(idGenerator = { "tx-11" })

        val value = manager.transaction {
            attributes["tenant"] = "alpha"

            manager.transaction {
                attributes["tenant"]
            }
        }

        assertEquals("alpha", value)
    }

    @Test
    fun closedTransactionScopeRejectsRegistrationClearly() {
        val events = mutableListOf<String>()
        val manager = DefaultTransactionManager(idGenerator = { "tx-12" })
        lateinit var scope: TransactionScope

        manager.transaction {
            scope = this
        }

        val error = assertFailsWith<TransactionClosedException> {
            scope.register(RecordingParticipant(name = "late", order = 0, events = events))
        }

        assertTrue(error.message.orEmpty().contains("tx-12"))
        assertTrue(error.message.orEmpty().contains("COMMITTED"))
        assertEquals(emptyList(), events)
    }

    private class RecordingParticipant(
        override val name: String,
        override val order: Int,
        private val events: MutableList<String>,
        private val prepareFailure: Throwable? = null,
        private val commitFailure: Throwable? = null,
        private val rollbackFailure: Throwable? = null,
        private val closeFailure: Throwable? = null,
    ) : TransactionParticipant {
        override fun prepare(scope: TransactionScope) {
            events += "$name.prepare:${scope.id}"
            prepareFailure?.let { throw it }
        }

        override fun commit(scope: TransactionScope) {
            events += "$name.commit:${scope.id}"
            commitFailure?.let { throw it }
        }

        override fun rollback(scope: TransactionScope) {
            events += "$name.rollback:${scope.id}"
            rollbackFailure?.let { throw it }
        }

        override fun close(scope: TransactionScope) {
            events += "$name.close:${scope.id}"
            closeFailure?.let { throw it }
        }
    }

    private fun incrementalIds(vararg ids: String): () -> String {
        val queue = ArrayDeque(ids.toList())
        return { queue.removeFirst() }
    }
}
