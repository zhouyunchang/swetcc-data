package com.swetcc.data.hibernate.api

import com.swetcc.data.core.ResourceKey

public class HibernateSessionOpenException(
    public val mappingId: HibernateMappingSchemaId,
    public val resourceKey: ResourceKey,
    cause: Throwable,
) : HibernateMappingException(
    "Failed to open Hibernate session for mapping '$mappingId' and resource '${resourceKey.id}'.",
    cause,
)
