package com.swetcc.data.core

public class ResourceKeyMismatchException(
    requestedKey: ResourceKey,
    resource: Resource,
    registration: ResourceRegistration<out ResourceKey>,
) : ResourceException(
    "Resource provider '${registration.alias}' returned resource key '${resource.key.id}' " +
        "(${resource.key::class.simpleName ?: resource.key::class}) for requested key '${requestedKey.id}' " +
        "(${requestedKey::class.simpleName ?: requestedKey::class}).",
)
