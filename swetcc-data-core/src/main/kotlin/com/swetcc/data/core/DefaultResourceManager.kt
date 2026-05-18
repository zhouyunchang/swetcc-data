package com.swetcc.data.core

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import kotlin.reflect.KClass

public class DefaultResourceManager : ResourceManager {
    private val publicationProbe: ResourcePublicationProbe
    private val lock: Any = Any()
    private val providersByType: MutableMap<KClass<out ResourceKey>, ResourceProvider<out ResourceKey>> = linkedMapOf()
    private val providerTypesByAlias: MutableMap<String, KClass<out ResourceKey>> = linkedMapOf()
    private val resourcesByKey: MutableMap<ResourceKey, Resource> = linkedMapOf()
    private val pendingResolutionsByKey: MutableMap<ResourceKey, PendingResolution> = linkedMapOf()
    private var closed: Boolean = false

    public constructor() {
        publicationProbe = ResourcePublicationProbe.None
    }

    internal constructor(publicationProbe: ResourcePublicationProbe) {
        this.publicationProbe = publicationProbe
    }

    public override fun <T : ResourceKey> register(provider: ResourceProvider<T>) {
        synchronized(lock) {
            ensureOpen()
            val registration = provider.registration
            if (providersByType.containsKey(registration.keyType)) {
                throw DuplicateResourceProviderException(
                    "Resource provider already registered for key type '${registration.keyType.resourceKeyTypeName()}'.",
                )
            }
            if (providerTypesByAlias.containsKey(registration.alias)) {
                throw DuplicateResourceProviderException(
                    "Resource provider alias '${registration.alias}' is already registered.",
                )
            }
            providersByType[registration.keyType] = provider
            providerTypesByAlias[registration.alias] = registration.keyType
        }
    }

    public override fun resolve(key: ResourceKey): Resource {
        val plan = synchronized(lock) {
            ensureOpen()
            resourcesByKey[key]?.let { return it }
            pendingResolutionsByKey[key]?.let { return@synchronized ResolvePlan.Await(it) }
            val provider = findProvider(key)
            val pendingResolution = PendingResolution()
            pendingResolutionsByKey[key] = pendingResolution
            ResolvePlan.Resolve(provider = provider, pendingResolution = pendingResolution)
        }

        return when (plan) {
            is ResolvePlan.Await -> awaitResource(plan.pendingResolution)
            is ResolvePlan.Resolve -> resolveAndCache(
                key = key,
                provider = plan.provider,
                pendingResolution = plan.pendingResolution,
            )
        }
    }

    public override fun close(key: ResourceKey): Boolean {
        val closedPending = mutableListOf<PendingResolution>()
        val resource = synchronized(lock) {
            pendingResolutionsByKey.remove(key)?.let { closedPending += it }
            resourcesByKey.remove(key)
        }

        closedPending.forEach { pendingResolution ->
            pendingResolution.close(ResourceManagerClosedException("Resource resolution for key '${key.id}' was closed."))
        }

        resource?.let { cachedResource ->
            closeResource(key = key, resource = cachedResource)?.let { failure ->
                throw ResourceCloseException(
                    message = "Failed to close resource '${failure.key.id}'.",
                    cause = failure.error,
                )
            }
        }

        return resource != null || closedPending.isNotEmpty()
    }

    public override fun close() {
        val closedPending = mutableListOf<PendingResolution>()
        val resources = synchronized(lock) {
            if (closed) {
                return
            }
            closed = true
            closedPending += pendingResolutionsByKey.values
            pendingResolutionsByKey.clear()
            resourcesByKey.entries.map { it.key to it.value }.also {
                resourcesByKey.clear()
            }
        }

        closedPending.forEach { pendingResolution ->
            pendingResolution.close(ResourceManagerClosedException())
        }

        val failures = resources.mapNotNull { (key, resource) -> closeResource(key = key, resource = resource) }
        if (failures.isNotEmpty()) {
            throw aggregateCloseException(failures)
        }
    }

    private fun ensureOpen() {
        if (closed) {
            throw ResourceManagerClosedException()
        }
    }

    private fun findProvider(key: ResourceKey): ResourceProvider<out ResourceKey> =
        providersByType[key::class]
            ?: throw ResourceProviderNotFoundException(key)

    private fun resolveAndCache(
        key: ResourceKey,
        provider: ResourceProvider<out ResourceKey>,
        pendingResolution: PendingResolution,
    ): Resource =
        try {
            val resource = resolveFreshResource(provider = provider, key = key)
            validateResourceKey(key = key, resource = resource, registration = provider.registration)
            cacheResolvedResource(key = key, resource = resource, pendingResolution = pendingResolution)
        } catch (error: Throwable) {
            failPendingResolution(key = key, pendingResolution = pendingResolution, error = error)
            throw error
        }

    private fun cacheResolvedResource(
        key: ResourceKey,
        resource: Resource,
        pendingResolution: PendingResolution,
    ): Resource {
        val rejected = synchronized(lock) {
            if (pendingResolutionsByKey[key] !== pendingResolution) {
                pendingResolution.closedError() ?: ResourceManagerClosedException(
                    "Resource resolution for key '${key.id}' was closed before it completed.",
                )
            } else if (closed) {
                pendingResolutionsByKey.remove(key)
                ResourceManagerClosedException()
            } else {
                publicationProbe.beforePendingFutureCompleted()
                pendingResolution.resource.complete(resource)
                pendingResolutionsByKey.remove(key)
                resourcesByKey[key] = resource
                null
            }
        }

        rejected?.let { error ->
            pendingResolution.resource.completeExceptionally(error)
            try {
                resource.close()
            } catch (closeError: Throwable) {
                error.addSuppressed(closeError)
            }
            throw error
        }

        return resource
    }

    private fun failPendingResolution(
        key: ResourceKey,
        pendingResolution: PendingResolution,
        error: Throwable,
    ) {
        synchronized(lock) {
            if (pendingResolutionsByKey[key] === pendingResolution) {
                pendingResolutionsByKey.remove(key)
            }
        }
        pendingResolution.resource.completeExceptionally(error)
    }

    private fun awaitResource(pendingResolution: PendingResolution): Resource =
        try {
            pendingResolution.resource.get()
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ResourceException("Interrupted while waiting for resource resolution.", error)
        } catch (error: ExecutionException) {
            val cause = error.cause
            when (cause) {
                is RuntimeException -> throw cause
                is Error -> throw cause
                else -> throw ResourceException("Resource resolution failed.", cause)
            }
        }

    private fun closeResource(key: ResourceKey, resource: Resource): CloseFailure? =
        try {
            resource.close()
            null
        } catch (error: Throwable) {
            CloseFailure(key = key, error = error)
        }

    private fun aggregateCloseException(failures: List<CloseFailure>): ResourceCloseException {
        val ids = failures.joinToString(separator = ", ") { "'${it.key.id}'" }
        val error = ResourceCloseException("Failed to close ${failures.size} resources: $ids.")
        failures.forEach { error.addSuppressed(it.error) }
        return error
    }

    private fun resolveFreshResource(
        provider: ResourceProvider<out ResourceKey>,
        key: ResourceKey,
    ): Resource =
        try {
            provider.resolveUntyped(key)
        } catch (error: ProviderKeyTypeMismatchException) {
            throw error
        } catch (error: ResourceResolveException) {
            throw error
        } catch (error: Exception) {
            throw ResourceResolveException(key = key, registration = provider.registration, cause = error)
        }

    private fun validateResourceKey(
        key: ResourceKey,
        resource: Resource,
        registration: ResourceRegistration<out ResourceKey>,
    ) {
        if (resource.key != key) {
            val error = ResourceKeyMismatchException(requestedKey = key, resource = resource, registration = registration)
            try {
                resource.close()
            } catch (closeError: Throwable) {
                error.addSuppressed(closeError)
            }
            throw error
        }
    }

    private sealed interface ResolvePlan {
        public data class Await(
            public val pendingResolution: PendingResolution,
        ) : ResolvePlan

        public data class Resolve(
            public val provider: ResourceProvider<out ResourceKey>,
            public val pendingResolution: PendingResolution,
        ) : ResolvePlan
    }

    private class PendingResolution {
        public val resource: CompletableFuture<Resource> = CompletableFuture()
        @Volatile
        private var closedError: ResourceManagerClosedException? = null

        public fun close(error: ResourceManagerClosedException) {
            closedError = error
            resource.completeExceptionally(error)
        }

        public fun closedError(): ResourceManagerClosedException? = closedError
    }

    private data class CloseFailure(
        val key: ResourceKey,
        val error: Throwable,
    )
}

internal fun interface ResourcePublicationProbe {
    fun beforePendingFutureCompleted()

    companion object {
        val None: ResourcePublicationProbe = ResourcePublicationProbe {}
    }
}
