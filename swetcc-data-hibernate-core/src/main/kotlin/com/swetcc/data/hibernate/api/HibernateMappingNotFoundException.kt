package com.swetcc.data.hibernate.api

public class HibernateMappingNotFoundException(
    public val id: HibernateMappingSchemaId,
) : HibernateMappingException("Hibernate mapping is not registered for id '$id'.")
