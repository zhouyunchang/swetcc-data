package com.swetcc.data.mybatis.api

import java.io.InputStream

public class MybatisMapperLocation(
    public val id: String,
    public val openStream: () -> InputStream,
) {
    init {
        require(id.isNotBlank()) { "MyBatis mapper location id must not be blank." }
    }
}
