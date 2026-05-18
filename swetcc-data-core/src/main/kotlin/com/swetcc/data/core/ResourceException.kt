package com.swetcc.data.core

public open class ResourceException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
