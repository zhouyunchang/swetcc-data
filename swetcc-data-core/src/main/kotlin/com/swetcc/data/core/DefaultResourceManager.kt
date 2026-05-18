package com.swetcc.data.core

import kotlin.reflect.KClass

public class DefaultResourceManager : ResourceManager {
    private val lock: Any = Any()
    private val providersByType: MutableMap<KClass<out ResourceKey>, ResourceProvider<out ResourceKey>> = linkedMapOf()
    private val providerTypesByAlias: MutableMap<String, KClass<out ResourceKey>> = linkedMapOf()
    private val resourcesByKey: MutableMap<ResourceKey, Resource> = linkedMapOf()
    private var closed: Boolean = false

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
        synchronized(lock) {
            ensureOpen()
            resourcesByKey[key]?.let { return it }
            val provider = findProvider(key)
            val resource = resolveFreshResource(provider = provider, key = key)

            resourcesByKey[key] = resource
            return resource
        }
    }

    public override fun close(key: ResourceKey): Boolean {
        val resource = synchronized(lock) {
            resourcesByKey.remove(key)
        } ?: return false

        resource.close()
        return true
    }

    public override fun close() {
        val resources = synchronized(lock) {
            if (closed) {
                return
            }
            closed = true
            resourcesByKey.values.toList().also {
                resourcesByKey.clear()
            }
        }

        resources.forEach { it.close() }
    }

    private fun ensureOpen() {
        if (closed) {
            throw ResourceManagerClosedException()
        }
    }

    private fun findProvider(key: ResourceKey): ResourceProvider<out ResourceKey> =
        providersByType[key::class]
            ?: providersByType.values.firstOrNull { it.supports(key) }
            ?: throw ResourceProviderNotFoundException(key)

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
}
