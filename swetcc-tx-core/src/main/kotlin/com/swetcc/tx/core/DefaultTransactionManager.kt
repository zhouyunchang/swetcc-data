package com.swetcc.tx.core

import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

public class DefaultTransactionManager(
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val coordinatorFactory: TransactionCoordinatorFactory = TransactionCoordinatorFactory {
        DefaultTransactionCoordinator()
    },
    private val observers: List<TransactionObserver> = emptyList(),
) : TransactionManager {
    public constructor(
        idGenerator: () -> String = { UUID.randomUUID().toString() },
        coordinator: TransactionCoordinator,
        observers: List<TransactionObserver> = emptyList(),
    ) : this(
        idGenerator = idGenerator,
        coordinatorFactory = TransactionCoordinatorFactory { coordinator },
        observers = observers,
    )

    private val currentScopes: ThreadLocal<ArrayDeque<DefaultTransactionScope>> =
        ThreadLocal.withInitial { ArrayDeque() }

    public override fun current(): TransactionScope =
        currentOrNull() ?: throw NoActiveTransactionException()

    public override fun currentOrNull(): TransactionScope? =
        currentScopes.get().lastOrNull()

    public override fun <T> transaction(
        propagation: TransactionPropagation,
        block: TransactionScope.() -> T,
    ): T =
        when (propagation) {
            TransactionPropagation.REQUIRED -> {
                val existing = currentActiveScope()
                if (existing != null) {
                    existing.block()
                } else {
                    executeNewScope(block)
                }
            }

            TransactionPropagation.REQUIRES_NEW -> executeNewScope(block)

            TransactionPropagation.SUPPORTS -> {
                val existing = currentActiveScope()
                if (existing != null) {
                    existing.block()
                } else {
                    NoTransactionScope().block()
                }
            }

            TransactionPropagation.MANDATORY -> {
                val existing = currentActiveScope() ?: throw NoExistingTransactionException()
                existing.block()
            }

            TransactionPropagation.NEVER -> {
                if (currentActiveScope() != null) {
                    throw ExistingTransactionForbiddenException()
                }
                NoTransactionScope().block()
            }

            TransactionPropagation.NOT_SUPPORTED -> withSuspendedScopes(block)
        }

    public override suspend fun <T> inTransaction(
        propagation: TransactionPropagation,
        block: suspend TransactionScope.() -> T,
    ): T =
        when (propagation) {
            TransactionPropagation.REQUIRED -> {
                val existing = currentActiveScope()
                if (existing != null) {
                    existing.block()
                } else {
                    executeNewSuspendScope(block)
                }
            }

            TransactionPropagation.REQUIRES_NEW -> executeNewSuspendScope(block)

            TransactionPropagation.SUPPORTS -> {
                val existing = currentActiveScope()
                if (existing != null) {
                    existing.block()
                } else {
                    withSuspendedScopes(block)
                }
            }

            TransactionPropagation.MANDATORY -> {
                val existing = currentActiveScope() ?: throw NoExistingTransactionException()
                existing.block()
            }

            TransactionPropagation.NEVER -> {
                if (currentActiveScope() != null) {
                    throw ExistingTransactionForbiddenException()
                }
                withSuspendedScopes(block)
            }

            TransactionPropagation.NOT_SUPPORTED -> withSuspendedScopes(block)
        }

    private fun <T> executeNewScope(block: TransactionScope.() -> T): T {
        val scope = DefaultTransactionScope(id = idGenerator())
        val coordinator = coordinatorFactory.create()
        pushScope(scope)
        notifyBegan(scope)
        return try {
            val result = scope.block()
            if (scope.rollbackOnly) {
                val error = RollbackOnlyTransactionException(scope.id, scope.rollbackOnlyReason)
                rollbackAfterFailure(coordinator = coordinator, scope = scope, original = error)
                notifyRolledBack(scope)
                throw error
            }
            commit(coordinator = coordinator, scope = scope)
            notifyCommitted(scope)
            result
        } catch (error: Throwable) {
            if (scope.status == TransactionStatus.ACTIVE) {
                rollbackAfterFailure(coordinator = coordinator, scope = scope, original = error)
                notifyRolledBack(scope)
            }
            notifyFailed(scope = scope, error = error)
            throw error
        } finally {
            popScope(scope)
        }
    }

    private suspend fun <T> executeNewSuspendScope(block: suspend TransactionScope.() -> T): T {
        val scope = DefaultTransactionScope(id = idGenerator())
        val coordinator = coordinatorFactory.create()
        val newStack = snapshotScopes().also { it.addLast(scope) }
        return withContext(TransactionThreadContextElement(currentScopes, newStack)) {
            notifyBegan(scope)
            try {
                val result = scope.block()
                if (scope.rollbackOnly) {
                    val error = RollbackOnlyTransactionException(scope.id, scope.rollbackOnlyReason)
                    rollbackAfterFailure(coordinator = coordinator, scope = scope, original = error)
                    notifyRolledBack(scope)
                    throw error
                }
                commit(coordinator = coordinator, scope = scope)
                notifyCommitted(scope)
                result
            } catch (error: Throwable) {
                if (scope.status == TransactionStatus.ACTIVE) {
                    rollbackAfterFailure(coordinator = coordinator, scope = scope, original = error)
                    notifyRolledBack(scope)
                }
                notifyFailed(scope = scope, error = error)
                throw error
            } finally {
                popScope(scope)
            }
        }
    }

    private fun commit(coordinator: TransactionCoordinator, scope: DefaultTransactionScope) {
        scope.status = TransactionStatus.COMMITTING
        var primaryFailure: Throwable? = null
        var coordinatorInvoked = false
        try {
            scope.invokeBeforeCommit()
            coordinatorInvoked = true
            coordinator.commit(scope)
            scope.status = TransactionStatus.COMMITTED
            scope.invokeAfterCommit()
        } catch (error: Throwable) {
            primaryFailure = error
            if (!coordinatorInvoked) {
                rollbackBeforeParticipantCommit(coordinator = coordinator, scope = scope, original = error)
            } else {
                scope.status = TransactionStatus.FAILED
            }
            throw error
        } finally {
            finishScope(coordinator = coordinator, scope = scope, primary = primaryFailure)
        }
    }

    private fun rollback(coordinator: TransactionCoordinator, scope: DefaultTransactionScope) {
        scope.status = TransactionStatus.ROLLING_BACK
        var primaryFailure: Throwable? = null
        try {
            coordinator.rollback(scope)
            scope.status = TransactionStatus.ROLLED_BACK
            scope.invokeAfterRollback()
        } catch (error: Throwable) {
            primaryFailure = error
            scope.status = TransactionStatus.FAILED
            throw error
        } finally {
            finishScope(coordinator = coordinator, scope = scope, primary = primaryFailure)
        }
    }

    private fun rollbackBeforeParticipantCommit(
        coordinator: TransactionCoordinator,
        scope: DefaultTransactionScope,
        original: Throwable,
    ) {
        scope.status = TransactionStatus.ROLLING_BACK
        try {
            coordinator.rollback(scope)
            scope.status = TransactionStatus.ROLLED_BACK
            scope.invokeAfterRollback()
        } catch (rollbackError: Throwable) {
            scope.status = TransactionStatus.FAILED
            original.addSuppressed(rollbackError)
        }
    }

    private fun rollbackAfterFailure(
        coordinator: TransactionCoordinator,
        scope: DefaultTransactionScope,
        original: Throwable,
    ) {
        try {
            rollback(coordinator = coordinator, scope = scope)
        } catch (rollbackError: Throwable) {
            original.addSuppressed(rollbackError)
        }
    }

    private fun finishScope(
        coordinator: TransactionCoordinator,
        scope: DefaultTransactionScope,
        primary: Throwable?,
    ) {
        var completionFailure = primary
        scope.invokeAfterCompletion().forEach { failure ->
            completionFailure = appendFailure(completionFailure, failure)
        }
        closeAfterCompletion(coordinator = coordinator, scope = scope)?.let { failure ->
            completionFailure = appendFailure(completionFailure, failure)
        }
        if (primary == null && completionFailure != null) {
            throw completionFailure
        }
    }

    private fun closeAfterCompletion(coordinator: TransactionCoordinator, scope: TransactionScope): Throwable? =
        try {
            coordinator.close(scope)
            null
        } catch (error: Throwable) {
            error
        }

    private fun appendFailure(primary: Throwable?, secondary: Throwable): Throwable =
        primary?.also { it.addSuppressed(secondary) } ?: secondary

    private fun pushScope(scope: DefaultTransactionScope) {
        currentScopes.get().addLast(scope)
    }

    private fun popScope(scope: DefaultTransactionScope) {
        val stack = currentScopes.get()
        if (stack.lastOrNull() === scope) {
            stack.removeLast()
        } else {
            stack.remove(scope)
        }
        if (stack.isEmpty()) {
            currentScopes.remove()
        }
    }

    private fun currentActiveScope(): DefaultTransactionScope? =
        currentScopes.get().lastOrNull()?.takeIf { it.status == TransactionStatus.ACTIVE }

    private fun snapshotScopes(): ArrayDeque<DefaultTransactionScope> =
        ArrayDeque(currentScopes.get())

    private fun restoreScopes(scopes: ArrayDeque<DefaultTransactionScope>) {
        if (scopes.isEmpty()) {
            currentScopes.remove()
        } else {
            currentScopes.set(ArrayDeque(scopes))
        }
    }

    private fun <T> withSuspendedScopes(block: TransactionScope.() -> T): T {
        val previous = snapshotScopes()
        currentScopes.set(ArrayDeque())
        return try {
            NoTransactionScope().block()
        } finally {
            restoreScopes(previous)
        }
    }

    private suspend fun <T> withSuspendedScopes(block: suspend TransactionScope.() -> T): T =
        withContext(TransactionThreadContextElement(currentScopes, ArrayDeque())) {
            NoTransactionScope().block()
        }

    private fun notifyBegan(scope: TransactionScope) {
        notifyObservers { it.transactionBegan(scope) }
    }

    private fun notifyCommitted(scope: TransactionScope) {
        notifyObservers { it.transactionCommitted(scope) }
    }

    private fun notifyRolledBack(scope: TransactionScope) {
        notifyObservers { it.transactionRolledBack(scope) }
    }

    private fun notifyFailed(scope: TransactionScope, error: Throwable) {
        notifyObservers { it.transactionFailed(scope = scope, error = error) }
    }

    private fun notifyObservers(notification: (TransactionObserver) -> Unit) {
        observers.forEach { observer ->
            runCatching {
                notification(observer)
            }
        }
    }
}

private class DefaultTransactionScope(
    override val id: String,
) : TransactionScope, TransactionResourceScope, TransactionSynchronizationScope {
    private val registeredParticipants: MutableList<TransactionParticipant> = mutableListOf()
    private val boundResources: MutableMap<Any, Any> = linkedMapOf()
    private val registeredSynchronizations: MutableList<TransactionSynchronization> = mutableListOf()

    override var status: TransactionStatus = TransactionStatus.ACTIVE

    override var rollbackOnly: Boolean = false
        private set

    override val attributes: MutableMap<String, Any?> = linkedMapOf()

    var rollbackOnlyReason: String? = null
        private set

    override val participants: List<TransactionParticipant>
        get() = registeredParticipants.toList()

    override fun register(participant: TransactionParticipant) {
        ensureActive()
        registeredParticipants += participant
    }

    override fun setRollbackOnly(reason: String?) {
        ensureActive()
        rollbackOnly = true
        rollbackOnlyReason = reason
    }

    override fun getResource(key: Any): Any? =
        boundResources[key]

    override fun bindResource(key: Any, resource: Any) {
        ensureActive()
        boundResources[key] = resource
    }

    override fun unbindResource(key: Any): Any? {
        return boundResources.remove(key)
    }

    override fun hasResource(key: Any): Boolean =
        boundResources.containsKey(key)

    override fun registerSynchronization(synchronization: TransactionSynchronization) {
        ensureActive()
        registeredSynchronizations += synchronization
    }

    fun invokeBeforeCommit() {
        registeredSynchronizations.forEach { synchronization ->
            synchronization.beforeCommit(this)
        }
    }

    fun invokeAfterCommit() {
        registeredSynchronizations.forEach { synchronization ->
            synchronization.afterCommit(this)
        }
    }

    fun invokeAfterRollback() {
        registeredSynchronizations.asReversed().forEach { synchronization ->
            synchronization.afterRollback(this)
        }
    }

    fun invokeAfterCompletion(): List<TransactionSynchronizationException> =
        registeredSynchronizations.asReversed().mapNotNull { synchronization ->
            try {
                synchronization.afterCompletion(this, status)
                null
            } catch (error: Throwable) {
                TransactionSynchronizationException(
                    transactionId = id,
                    phase = "afterCompletion",
                    cause = error,
                )
            }
        }

    private fun ensureActive() {
        if (status != TransactionStatus.ACTIVE) {
            throw TransactionClosedException(id, status)
        }
    }
}

private class NoTransactionScope : TransactionScope {
    override val id: String = "none"

    override val status: TransactionStatus = TransactionStatus.NONE

    override val rollbackOnly: Boolean = false

    override val attributes: MutableMap<String, Any?> = linkedMapOf()

    override val participants: List<TransactionParticipant> = emptyList()

    override fun register(participant: TransactionParticipant) {
        throw NoActiveTransactionException()
    }

    override fun setRollbackOnly(reason: String?) {
    }
}

private class TransactionThreadContextElement(
    private val threadLocal: ThreadLocal<ArrayDeque<DefaultTransactionScope>>,
    private val scopes: ArrayDeque<DefaultTransactionScope>,
) : ThreadContextElement<ArrayDeque<DefaultTransactionScope>>,
    AbstractCoroutineContextElement(TransactionThreadContextElement) {
    companion object Key : CoroutineContext.Key<TransactionThreadContextElement>

    override fun updateThreadContext(context: CoroutineContext): ArrayDeque<DefaultTransactionScope> {
        val previous = ArrayDeque(threadLocal.get())
        threadLocal.set(ArrayDeque(scopes))
        return previous
    }

    override fun restoreThreadContext(context: CoroutineContext, oldState: ArrayDeque<DefaultTransactionScope>) {
        if (oldState.isEmpty()) {
            threadLocal.remove()
        } else {
            threadLocal.set(oldState)
        }
    }
}
