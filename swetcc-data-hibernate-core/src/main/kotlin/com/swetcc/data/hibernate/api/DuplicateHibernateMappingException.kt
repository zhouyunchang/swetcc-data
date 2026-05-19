package com.swetcc.data.hibernate.api

public class DuplicateHibernateMappingException(
    public val id: HibernateMappingSchemaId,
) : HibernateMappingException("Hibernate mapping is already registered for id '$id'.")
