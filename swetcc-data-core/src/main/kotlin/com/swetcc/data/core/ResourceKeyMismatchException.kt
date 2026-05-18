package com.swetcc.data.core

public class ResourceKeyMismatchException(
    requestedKey: ResourceKey,
    resource: Resource,
    registration: ResourceRegistration<out ResourceKey>,
) : ResourceException(
    "Resource provider '${registration.alias}' returned resource key '${resource.key.id}' for requested key '${requestedKey.id}'.",
)
