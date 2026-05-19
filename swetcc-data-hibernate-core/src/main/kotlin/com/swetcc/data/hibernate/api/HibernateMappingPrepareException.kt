package com.swetcc.data.hibernate.api

public class HibernateMappingPrepareException(
    public val id: HibernateMappingSchemaId,
    cause: Throwable,
) : HibernateMappingException("Failed to prepare Hibernate mapping for id '$id'.", cause)
