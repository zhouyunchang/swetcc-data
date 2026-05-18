package com.swetcc.tx.core

public class ExistingTransactionForbiddenException :
    TransactionException("An existing transaction is forbidden for NEVER propagation.")
