package com.swetcc.tx.core

public class NoExistingTransactionException :
    TransactionException("An existing transaction is required for MANDATORY propagation.")
