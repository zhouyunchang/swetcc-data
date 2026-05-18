package com.swetcc.data.core

public class ResourceKeyMismatchException(
    requestedKey: ResourceKey,
    resource: Resource,
    registration: ResourceRegistration<out ResourceKey>,
) : ResourceException(
    "Resource provider '${registration.alias}' returned resource key '${resource.key.id}' " +
        "(${resource.key::class.resourceKeyTypeName()}) for requested key '${requestedKey.id}' " +
        "(${requestedKey::class.resourceKeyTypeName()}).",
)
