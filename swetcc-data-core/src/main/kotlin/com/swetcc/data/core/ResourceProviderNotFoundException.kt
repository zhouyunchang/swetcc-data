package com.swetcc.data.core

public class ResourceProviderNotFoundException(
    key: ResourceKey,
) : ResourceException("No resource provider registered for key type '${key::class.resourceKeyTypeName()}' and id '${key.id}'.")
