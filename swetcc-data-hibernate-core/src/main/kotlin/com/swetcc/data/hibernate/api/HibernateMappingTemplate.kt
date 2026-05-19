package com.swetcc.data.hibernate.api

import org.hibernate.SessionFactory

public data class HibernateMappingTemplate(
    public val definition: HibernateMappingDefinition,
    public val sessionFactory: SessionFactory,
)
