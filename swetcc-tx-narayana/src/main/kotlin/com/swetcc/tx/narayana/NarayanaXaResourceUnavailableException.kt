package com.swetcc.tx.narayana

import com.swetcc.data.core.ResourceKey

public class NarayanaXaResourceUnavailableException(
    public val key: ResourceKey,
) : RuntimeException("JDBC resource '${key.id}' does not expose an XADataSource.")
