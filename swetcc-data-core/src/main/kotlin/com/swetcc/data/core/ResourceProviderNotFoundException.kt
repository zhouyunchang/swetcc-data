package com.swetcc.data.core

public class ResourceProviderNotFoundException(
    key: ResourceKey,
) : ResourceException("No resource provider registered for key type '${key::class.simpleName ?: key::class}' and id '${key.id}'.")
