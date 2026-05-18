package com.swetcc.data.mybatis.api

@JvmInline
public value class MybatisMappingSchemaId(
    public val value: String,
) {
    init {
        require(value.isNotBlank()) { "MyBatis mapping schema id must not be blank." }
    }

    override fun toString(): String = value
}
