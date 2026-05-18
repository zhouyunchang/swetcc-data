package com.swetcc.data.core

public class ProviderKeyTypeMismatchException(
    registration: ResourceRegistration<out ResourceKey>,
    key: ResourceKey,
) : ResourceException(
    "Resource provider '${registration.alias}' supports key type '${registration.keyType.resourceKeyTypeName()}', " +
        "but received '${key::class.resourceKeyTypeName()}' with id '${key.id}'.",
)
