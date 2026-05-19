package com.swetcc.data.hibernate.api

public open class HibernateMappingException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
