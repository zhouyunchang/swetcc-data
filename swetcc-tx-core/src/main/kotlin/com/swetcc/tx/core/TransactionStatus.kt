package com.swetcc.tx.core

public enum class TransactionStatus {
    NONE,
    ACTIVE,
    COMMITTING,
    COMMITTED,
    ROLLING_BACK,
    ROLLED_BACK,
    FAILED,
}
