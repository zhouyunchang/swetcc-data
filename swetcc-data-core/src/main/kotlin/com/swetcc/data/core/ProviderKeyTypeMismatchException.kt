package com.swetcc.data.core

public class ProviderKeyTypeMismatchException(
    registration: ResourceRegistration<out ResourceKey>,
    key: ResourceKey,
) : ResourceException(
    "Resource provider '${registration.alias}' supports key type '${registration.keyType.simpleName ?: registration.keyType}', " +
        "but received '${key::class.simpleName ?: key::class}' with id '${key.id}'.",
)
