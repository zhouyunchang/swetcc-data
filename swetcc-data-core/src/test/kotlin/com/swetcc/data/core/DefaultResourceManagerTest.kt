package com.swetcc.data.core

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

    private class TestResource(
        override val key: ResourceKey,
    ) : Resource {
        var closeCount: Int = 0
            private set

        override fun close() {
            closeCount += 1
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
}
