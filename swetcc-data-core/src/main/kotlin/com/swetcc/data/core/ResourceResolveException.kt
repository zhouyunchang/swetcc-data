package com.swetcc.data.core

public class ResourceResolveException(
    key: ResourceKey,
    registration: ResourceRegistration<out ResourceKey>,
    cause: Throwable,
) : ResourceException(
    "Resource provider '${registration.alias}' failed to resolve key '${key.id}'.",
    cause,
)
