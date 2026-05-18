package com.swetcc.tx.integration

public class DuplicateExternalTransactionCoordinatorProviderException(
    public val name: String,
) : RuntimeException("External transaction coordinator provider '$name' is already registered.")
