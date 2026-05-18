package com.swetcc.tx.narayana

import javax.transaction.xa.XAResource

public interface NarayanaTransactionDriver {
    public fun begin(timeoutSeconds: Int? = null)

    public fun enlistResource(resource: XAResource): Boolean

    public fun commit()

    public fun rollback()

    public fun status(): Int
}
