package com.swetcc.data.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultResourceManagerTest {
    @Test
    fun registeredProviderResolvesMatchingResourceKey() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) }

        manager.register(provider)

        val resource = manager.resolve(key)

        assertEquals(key, resource.key)
        assertEquals(listOf(key), provider.resolvedKeys)
    }

    @Test
    fun resolvingSameKeyReturnsCachedResource() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) }
        manager.register(provider)

        val first = manager.resolve(key)
        val second = manager.resolve(key)

        assertSame(first, second)
        assertEquals(listOf(key), provider.resolvedKeys)
    }

    @Test
    fun differentResourceKeyTypesUseDifferentProviders() {
        val manager = DefaultResourceManager()
        val alphaKey = AlphaKey("alpha-1")
        val betaKey = BetaKey("beta-1")
        val alphaProvider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) }
        val betaProvider = RecordingProvider(BetaKey::class, "beta") { TestResource(it) }

        manager.register(alphaProvider)
        manager.register(betaProvider)

        assertEquals(alphaKey, manager.resolve(alphaKey).key)
        assertEquals(betaKey, manager.resolve(betaKey).key)
        assertEquals(listOf(alphaKey), alphaProvider.resolvedKeys)
        assertEquals(listOf(betaKey), betaProvider.resolvedKeys)
    }

    @Test
    fun unregisteredKeyTypeThrowsClearError() {
        val manager = DefaultResourceManager()
        val key = BetaKey("beta-1")

        val error = assertFailsWith<ResourceProviderNotFoundException> {
            manager.resolve(key)
        }

        assertTrue(error.message.orEmpty().contains("BetaKey"))
        assertTrue(error.message.orEmpty().contains(key.id))
    }

    @Test
    fun registeringDuplicateProviderForKeyTypeThrows() {
        val manager = DefaultResourceManager()
        manager.register(RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) })

        val error = assertFailsWith<DuplicateResourceProviderException> {
            manager.register(RecordingProvider(AlphaKey::class, "alpha-replacement") { TestResource(it) })
        }

        assertTrue(error.message.orEmpty().contains("AlphaKey"))
    }

    @Test
    fun providerUntypedBridgeRejectsMismatchedKey() {
        val provider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) }

        val error = assertFailsWith<ProviderKeyTypeMismatchException> {
            provider.resolveUntyped(BetaKey("beta-1"))
        }

        assertTrue(error.message.orEmpty().contains("alpha"))
    }

    @Test
    fun providerUntypedBridgeUsesRegistrationKeyTypeEvenWhenSupportsIsOverridden() {
        val provider = object : ResourceProvider<AlphaKey> {
            override val registration: ResourceRegistration<AlphaKey> =
                ResourceRegistration(keyType = AlphaKey::class, alias = "alpha", description = "test provider")

            override fun supports(key: ResourceKey): Boolean = true

            override fun resolve(key: AlphaKey): Resource = TestResource(key)
        }

        val error = assertFailsWith<ProviderKeyTypeMismatchException> {
            provider.resolveUntyped(BetaKey("beta-1"))
        }

        assertTrue(error.message.orEmpty().contains("alpha"))
        assertTrue(error.message.orEmpty().contains("BetaKey"))
    }

    @Test
    fun resourceRegistrationSupportsOnlyExactKeyType() {
        val registration = ResourceRegistration(keyType = ParentKey::class, alias = "parent")

        assertTrue(registration.supports(ParentKey("parent-1")))
        assertFalse(registration.supports(ChildKey("child-1")))
    }

    @Test
    fun managerDoesNotFallbackToPolymorphicProviderRegistration() {
        val manager = DefaultResourceManager()
        val childKey = ChildKey("child-1")
        val provider = RecordingProvider(ParentKey::class, "parent") { TestResource(it) }
        manager.register(provider)

        val error = assertFailsWith<ResourceProviderNotFoundException> {
            manager.resolve(childKey)
        }

        assertTrue(error.message.orEmpty().contains("ChildKey"))
        assertTrue(provider.resolvedKeys.isEmpty())
    }

    @Test
    fun providerResolveFailureIsWrapped() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val failure = IllegalStateException("boom")
        val provider = RecordingProvider(AlphaKey::class, "alpha") { throw failure }
        manager.register(provider)

        val error = assertFailsWith<ResourceResolveException> {
            manager.resolve(key)
        }

        assertSame(failure, error.cause)
        assertTrue(error.message.orEmpty().contains(key.id))
    }

    @Test
    fun providerAssertionErrorCleansPendingResolutionAndWakesSameKeyWaiter() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val failure = AssertionError("boom")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { requestedKey, attempt ->
            if (attempt == 1) {
                throw failure
            }
            TestResource(requestedKey)
        }
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val resolving = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            val waiterThread = AtomicReference<Thread>()
            val waiter = executor.submit<Resource> {
                waiterThread.set(Thread.currentThread())
                manager.resolve(key)
            }
            assertThreadWaits(waiterThread, "Same-key waiter should wait on the in-flight resolution.")

            provider.releaseFirstResolve.countDown()

            assertSame(failure, assertFutureFailsWith<AssertionError>(resolving))
            assertSame(failure, assertFutureFailsWith<AssertionError>(waiter))
            assertEquals(key, manager.resolve(key).key)
            assertEquals(2, provider.resolveCount.get())
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun resolvingResourceWithDifferentKeyThrowsAndDoesNotCacheResource() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val wrongKey = AlphaKey("alpha-2")
        var attempts = 0
        val provider = RecordingProvider(AlphaKey::class, "alpha") { requestedKey ->
            attempts += 1
            if (attempts == 1) {
                TestResource(wrongKey)
            } else {
                TestResource(requestedKey)
            }
        }
        manager.register(provider)

        val error = assertFailsWith<ResourceException> {
            manager.resolve(key)
        }

        assertTrue(error.message.orEmpty().contains("alpha"))
        assertTrue(error.message.orEmpty().contains(key.id))
        assertTrue(error.message.orEmpty().contains(wrongKey.id))
        assertEquals(key, manager.resolve(key).key)
        assertEquals(listOf(key, key), provider.resolvedKeys)
    }

    @Test
    fun wrongKeyResourceIsClosedAndCloseFailureIsSuppressedOnMismatch() {
        val manager = DefaultResourceManager()
        val requestedKey = AlphaKey("shared-id")
        val returnedKey = BetaKey("shared-id")
        val closeFailure = IllegalStateException("wrong resource close failed")
        val wrongResource = TestResource(returnedKey, closeFailure = closeFailure)
        val provider = RecordingProvider(AlphaKey::class, "alpha") { wrongResource }
        manager.register(provider)

        val error = assertFailsWith<ResourceKeyMismatchException> {
            manager.resolve(requestedKey)
        }

        assertTrue(error.message.orEmpty().contains("AlphaKey"))
        assertTrue(error.message.orEmpty().contains("BetaKey"))
        assertTrue(error.message.orEmpty().contains(requestedKey.id))
        assertEquals(1, wrongResource.closeCount)
        assertEquals(listOf(closeFailure), error.suppressed.toList())
    }

    @Test
    fun concurrentResolvesForSameKeyCreateOneResource() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = ConcurrentProvider(AlphaKey::class, "alpha")
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit<Resource> { manager.resolve(key) }
            val second = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            provider.releaseFirstResolve.countDown()

            assertSame(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))
            assertEquals(1, provider.resolveCount.get())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun concurrentResolvesForDifferentKeysDoNotHoldManagerWideLockDuringProviderResolution() {
        val manager = DefaultResourceManager()
        val firstKey = AlphaKey("alpha-1")
        val secondKey = AlphaKey("alpha-2")
        val provider = ConcurrentProvider(AlphaKey::class, "alpha")
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit<Resource> { manager.resolve(firstKey) }
            val second = executor.submit<Resource> { manager.resolve(secondKey) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))

            assertTrue(
                provider.secondResolveStarted.await(5, TimeUnit.SECONDS),
                "Second key should enter provider resolution while first key is still resolving.",
            )
            provider.releaseFirstResolve.countDown()

            assertEquals(firstKey, first.get(5, TimeUnit.SECONDS).key)
            assertEquals(secondKey, second.get(5, TimeUnit.SECONDS).key)
            assertEquals(2, provider.resolveCount.get())
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun closingManagerWhileSameKeyWaiterIsPendingWakesWaiterWithClosedError() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { requestedKey, _ -> TestResource(requestedKey) }
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val resolving = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            val waiterThread = AtomicReference<Thread>()
            val waiter = executor.submit<Resource> {
                waiterThread.set(Thread.currentThread())
                manager.resolve(key)
            }
            assertThreadWaits(waiterThread, "Same-key waiter should be pending before manager close.")

            manager.close()

            assertFutureFailsWith<ResourceManagerClosedException>(waiter)
            provider.releaseFirstResolve.countDown()
            assertFutureFailsWith<ResourceManagerClosedException>(resolving)
            val returnedAfterClose = provider.firstReturnedResource as TestResource
            assertEquals(1, returnedAfterClose.closeCount)
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun providerAssertionErrorAfterManagerCloseFailsResolverAndWaiterWithClosedError() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val failure = AssertionError("provider failed after manager close")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { _, _ -> throw failure }
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val resolving = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            val waiterThread = AtomicReference<Thread>()
            val waiter = executor.submit<Resource> {
                waiterThread.set(Thread.currentThread())
                manager.resolve(key)
            }
            assertThreadWaits(waiterThread, "Same-key waiter should be pending before manager close.")

            manager.close()
            provider.releaseFirstResolve.countDown()

            val resolvingError = assertFutureFailsWith<ResourceManagerClosedException>(resolving)
            val waiterError = assertFutureFailsWith<ResourceManagerClosedException>(waiter)
            assertEquals(listOf(failure), resolvingError.suppressed.toList())
            assertLateSuppressedFailureIsBestEffort(waiterError, failure)
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun closingSingleKeyWhileResolutionIsPendingWakesWaiterWithClosedError() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { requestedKey, _ -> TestResource(requestedKey) }
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            val waiterThread = AtomicReference<Thread>()
            val waiter = executor.submit<Resource> {
                waiterThread.set(Thread.currentThread())
                manager.resolve(key)
            }
            assertThreadWaits(waiterThread, "Same-key waiter should be pending before key close.")

            assertTrue(manager.close(key))

            assertFutureFailsWith<ResourceManagerClosedException>(waiter)
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun providerAssertionErrorAfterSingleKeyCloseFailsResolverAndWaiterWithClosedError() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val failure = AssertionError("provider failed after key close")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { _, _ -> throw failure }
        manager.register(provider)

        val executor = Executors.newFixedThreadPool(2)
        try {
            val resolving = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))
            val waiterThread = AtomicReference<Thread>()
            val waiter = executor.submit<Resource> {
                waiterThread.set(Thread.currentThread())
                manager.resolve(key)
            }
            assertThreadWaits(waiterThread, "Same-key waiter should be pending before key close.")

            assertTrue(manager.close(key))
            provider.releaseFirstResolve.countDown()

            val resolvingError = assertFutureFailsWith<ResourceManagerClosedException>(resolving)
            val waiterError = assertFutureFailsWith<ResourceManagerClosedException>(waiter)
            assertEquals(listOf(failure), resolvingError.suppressed.toList())
            assertLateSuppressedFailureIsBestEffort(waiterError, failure)
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun resourceReturnedAfterSingleKeyCloseIsClosedAndNotCached() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = BlockingProvider(AlphaKey::class, "alpha") { requestedKey, _ -> TestResource(requestedKey) }
        manager.register(provider)

        val executor = Executors.newSingleThreadExecutor()
        try {
            val resolving = executor.submit<Resource> { manager.resolve(key) }
            assertTrue(provider.firstResolveStarted.await(5, TimeUnit.SECONDS))

            assertTrue(manager.close(key))
            provider.releaseFirstResolve.countDown()

            assertFutureFailsWith<ResourceManagerClosedException>(resolving)
            val returnedAfterClose = provider.firstReturnedResource as TestResource
            assertEquals(1, returnedAfterClose.closeCount)

            val fresh = manager.resolve(key)

            assertNotSame(returnedAfterClose, fresh)
            assertEquals(2, provider.resolveCount.get())
        } finally {
            provider.releaseFirstResolve.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun closingSingleKeyClosesCachedResourceAndAllowsFreshResolve() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val provider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) }
        manager.register(provider)

        val first = manager.resolve(key) as TestResource

        assertTrue(manager.close(key))
        assertEquals(1, first.closeCount)

        val second = manager.resolve(key)

        assertNotSame(first, second)
        assertEquals(2, provider.resolvedKeys.size)
    }

    @Test
    fun closingSingleKeyReportsResourceCloseFailure() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")
        val failure = IllegalStateException("alpha close failed")
        val provider = RecordingProvider(AlphaKey::class, "alpha") { TestResource(it, closeFailure = failure) }
        manager.register(provider)
        val resource = manager.resolve(key) as TestResource

        val error = assertFailsWith<ResourceException> {
            manager.close(key)
        }

        assertTrue(error.message.orEmpty().contains(key.id))
        assertSame(failure, error.cause)
        assertEquals(1, resource.closeCount)
    }

    @Test
    fun closingMissingKeyDoesNotCallAnyResource() {
        val manager = DefaultResourceManager()
        val key = AlphaKey("alpha-1")

        assertFalse(manager.close(key))
    }

    @Test
    fun closingAllResourcesClosesEachCachedResourceOnce() {
        val manager = DefaultResourceManager()
        val alphaKey = AlphaKey("alpha-1")
        val betaKey = BetaKey("beta-1")
        manager.register(RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) })
        manager.register(RecordingProvider(BetaKey::class, "beta") { TestResource(it) })
        val alpha = manager.resolve(alphaKey) as TestResource
        val beta = manager.resolve(betaKey) as TestResource

        manager.close()
        manager.close()

        assertEquals(1, alpha.closeCount)
        assertEquals(1, beta.closeCount)
    }

    @Test
    fun closingAllResourcesAttemptsEveryCloseAndAggregatesFailures() {
        val manager = DefaultResourceManager()
        val alphaKey = AlphaKey("alpha-1")
        val betaKey = BetaKey("beta-1")
        val parentKey = ParentKey("parent-1")
        val alphaFailure = IllegalStateException("alpha close failed")
        val betaFailure = IllegalArgumentException("beta close failed")
        manager.register(RecordingProvider(AlphaKey::class, "alpha") { TestResource(it, closeFailure = alphaFailure) })
        manager.register(RecordingProvider(BetaKey::class, "beta") { TestResource(it, closeFailure = betaFailure) })
        manager.register(RecordingProvider(ParentKey::class, "parent") { TestResource(it) })
        val alpha = manager.resolve(alphaKey) as TestResource
        val beta = manager.resolve(betaKey) as TestResource
        val parent = manager.resolve(parentKey) as TestResource

        val error = assertFailsWith<ResourceException> {
            manager.close()
        }

        assertTrue(error.message.orEmpty().contains("2"))
        assertTrue(error.message.orEmpty().contains(alphaKey.id))
        assertTrue(error.message.orEmpty().contains(betaKey.id))
        assertEquals(setOf(alphaFailure, betaFailure), error.suppressed.toSet())
        assertEquals(1, alpha.closeCount)
        assertEquals(1, beta.closeCount)
        assertEquals(1, parent.closeCount)
    }

    @Test
    fun closingAllResourcesContinuesWhenCloseThrowsErrorAndAggregatesFailure() {
        val manager = DefaultResourceManager()
        val alphaKey = AlphaKey("alpha-1")
        val betaKey = BetaKey("beta-1")
        val alphaFailure = AssertionError("alpha close failed")
        manager.register(RecordingProvider(AlphaKey::class, "alpha") { TestResource(it, closeFailure = alphaFailure) })
        manager.register(RecordingProvider(BetaKey::class, "beta") { TestResource(it) })
        val alpha = manager.resolve(alphaKey) as TestResource
        val beta = manager.resolve(betaKey) as TestResource

        val error = assertFailsWith<ResourceCloseException> {
            manager.close()
        }

        assertTrue(error.message.orEmpty().contains("1"))
        assertTrue(error.message.orEmpty().contains(alphaKey.id))
        assertEquals(listOf(alphaFailure), error.suppressed.toList())
        assertEquals(1, alpha.closeCount)
        assertEquals(1, beta.closeCount)
    }

    @Test
    fun closedManagerRejectsRegisterAndResolve() {
        val manager = DefaultResourceManager()
        manager.close()

        assertFailsWith<ResourceManagerClosedException> {
            manager.register(RecordingProvider(AlphaKey::class, "alpha") { TestResource(it) })
        }
        assertFailsWith<ResourceManagerClosedException> {
            manager.resolve(AlphaKey("alpha-1"))
        }
    }

    private data class AlphaKey(override val id: String) : ResourceKey

    private data class BetaKey(override val id: String) : ResourceKey

    private open class ParentKey(override val id: String) : ResourceKey

    private class ChildKey(id: String) : ParentKey(id)

    private class TestResource(
        override val key: ResourceKey,
        private val closeFailure: Throwable? = null,
    ) : Resource {
        var closeCount: Int = 0
            private set

        override fun close() {
            closeCount += 1
            closeFailure?.let { throw it }
        }
    }

    private class RecordingProvider<T : ResourceKey>(
        keyType: KClass<T>,
        alias: String,
        private val factory: (T) -> Resource,
    ) : ResourceProvider<T> {
        override val registration: ResourceRegistration<T> =
            ResourceRegistration(keyType = keyType, alias = alias, description = "test provider")
        val resolvedKeys: MutableList<T> = mutableListOf()

        override fun resolve(key: T): Resource {
            resolvedKeys += key
            return factory(key)
        }
    }

    private class ConcurrentProvider<T : ResourceKey>(
        keyType: KClass<T>,
        alias: String,
    ) : ResourceProvider<T> {
        override val registration: ResourceRegistration<T> =
            ResourceRegistration(keyType = keyType, alias = alias, description = "test provider")
        val resolveCount: AtomicInteger = AtomicInteger(0)
        val firstResolveStarted: CountDownLatch = CountDownLatch(1)
        val secondResolveStarted: CountDownLatch = CountDownLatch(1)
        val releaseFirstResolve: CountDownLatch = CountDownLatch(1)

        override fun resolve(key: T): Resource {
            val count = resolveCount.incrementAndGet()
            if (count == 1) {
                firstResolveStarted.countDown()
                releaseFirstResolve.await(5, TimeUnit.SECONDS)
            } else {
                secondResolveStarted.countDown()
            }
            return TestResource(key)
        }
    }

    private class BlockingProvider<T : ResourceKey>(
        keyType: KClass<T>,
        alias: String,
        private val factory: (T, Int) -> Resource,
    ) : ResourceProvider<T> {
        override val registration: ResourceRegistration<T> =
            ResourceRegistration(keyType = keyType, alias = alias, description = "test provider")
        val resolveCount: AtomicInteger = AtomicInteger(0)
        val firstResolveStarted: CountDownLatch = CountDownLatch(1)
        val releaseFirstResolve: CountDownLatch = CountDownLatch(1)

        @Volatile
        var firstReturnedResource: Resource? = null
            private set

        override fun resolve(key: T): Resource {
            val attempt = resolveCount.incrementAndGet()
            if (attempt == 1) {
                firstResolveStarted.countDown()
                releaseFirstResolve.await()
            }
            val resource = factory(key, attempt)
            if (attempt == 1) {
                firstReturnedResource = resource
            }
            return resource
        }
    }

    private inline fun <reified T : Throwable> assertFutureFailsWith(future: Future<*>): T {
        val error = assertFailsWith<ExecutionException> {
            future.get(5, TimeUnit.SECONDS)
        }
        val cause = error.cause
        assertTrue(cause is T, "Expected ${T::class.simpleName}, but was ${cause?.javaClass?.name}.")
        return cause
    }

    private fun assertThreadWaits(thread: AtomicReference<Thread>, message: String) {
        assertTrue(
            waitUntil {
                when (thread.get()?.state) {
                    Thread.State.WAITING,
                    Thread.State.TIMED_WAITING,
                    -> true
                    else -> false
                }
            },
            message,
        )
    }

    private fun assertLateSuppressedFailureIsBestEffort(error: Throwable, failure: Throwable) {
        assertTrue(
            error.suppressed.isEmpty() || error.suppressed.toList() == listOf(failure),
            "Late provider failure diagnostics are best-effort for waiters.",
        )
    }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            if (condition()) {
                return true
            }
            Thread.sleep(10)
        }
        return condition()
    }
}
