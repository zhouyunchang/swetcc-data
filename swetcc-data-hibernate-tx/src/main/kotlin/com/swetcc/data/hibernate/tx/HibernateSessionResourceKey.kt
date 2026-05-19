package com.swetcc.data.hibernate.tx

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId

public data class HibernateSessionResourceKey(
    public val mappingId: HibernateMappingSchemaId,
    public val resourceKey: ResourceKey,
)
