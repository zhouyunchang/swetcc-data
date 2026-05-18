package com.swetcc.tx.integration

public class ExternalTransactionCoordinatorProviderNotFoundException(
    public val name: String,
) : RuntimeException("External transaction coordinator provider '$name' is not registered.")
