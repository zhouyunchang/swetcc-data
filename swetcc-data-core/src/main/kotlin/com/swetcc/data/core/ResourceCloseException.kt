package com.swetcc.data.core

public class ResourceCloseException(
    message: String,
    cause: Throwable? = null,
) : ResourceException(message = message, cause = cause)
