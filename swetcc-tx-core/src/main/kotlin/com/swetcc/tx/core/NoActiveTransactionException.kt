package com.swetcc.tx.core

public class NoActiveTransactionException : TransactionException("No active transaction is bound to the current thread.")
