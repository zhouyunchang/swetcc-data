package com.swetcc.data.hibernate.api

import org.hibernate.boot.MetadataSources

public fun interface HibernateMetadataSourcesCustomizer {
    public fun customize(metadataSources: MetadataSources)
}
