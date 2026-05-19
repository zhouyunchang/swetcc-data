package com.swetcc.data.hibernate.api

import com.swetcc.data.core.ResourceKey
import org.hibernate.Session

public interface HibernateSessionManager {
    public fun <T> withSession(
        mappingId: HibernateMappingSchemaId,
        resourceKey: ResourceKey,
        block: (Session) -> T,
    ): T
}
