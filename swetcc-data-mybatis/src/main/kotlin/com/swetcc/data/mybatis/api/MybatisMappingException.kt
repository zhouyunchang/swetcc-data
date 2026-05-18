package com.swetcc.data.mybatis.api

public open class MybatisMappingException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
