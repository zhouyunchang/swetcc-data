package com.swetcc.data.hibernate.api

@JvmInline
public value class HibernateMappingSchemaId(
    public val value: String,
) {
    init {
        require(value.isNotBlank()) { "Hibernate mapping schema id must not be blank." }
    }

    override fun toString(): String = value
}
