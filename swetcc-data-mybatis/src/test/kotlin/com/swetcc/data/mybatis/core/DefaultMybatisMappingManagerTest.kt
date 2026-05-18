package com.swetcc.data.mybatis.core

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.mybatis.api.DuplicateMybatisMappingException
import com.swetcc.data.mybatis.api.MybatisMapperLocation
import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.api.MybatisMappingNotFoundException
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import java.io.ByteArrayInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.apache.ibatis.annotations.Select

class DefaultMybatisMappingManagerTest {
    @Test
    fun registersAndGetsMappingDefinitionWithoutDatasourceCoupling() {
        val manager = DefaultMybatisMappingManager()
        val definition = MybatisMappingDefinition(
            id = MybatisMappingSchemaId("orders"),
            environmentId = "orders-env",
            mapperTypes = setOf(OrderMapper::class.java),
        )

        manager.register(definition)

        assertSame(definition, manager.get(definition.id))
        assertFalse(
            MybatisMappingDefinition::class.java.declaredFields.any { field ->
                ResourceKey::class.java.isAssignableFrom(field.type)
            },
            "Mapping metadata must not carry a ResourceKey; runtime code combines mappingId and resourceKey explicitly.",
        )
    }

    @Test
    fun failsWhenRegisteringDuplicateMappingId() {
        val manager = DefaultMybatisMappingManager()
        val id = MybatisMappingSchemaId("orders")

        manager.register(MybatisMappingDefinition(id = id))

        val error = assertFailsWith<DuplicateMybatisMappingException> {
            manager.register(MybatisMappingDefinition(id = id, environmentId = "other"))
        }
        assertEquals(id, error.id)
    }

    @Test
    fun failsWhenGettingMissingMapping() {
        val manager = DefaultMybatisMappingManager()
        val id = MybatisMappingSchemaId("missing")

        val error = assertFailsWith<MybatisMappingNotFoundException> {
            manager.get(id)
        }

        assertEquals(id, error.id)
    }

    @Test
    fun preparesMapperTypesIntoDatasourceLessTemplate() {
        val manager = DefaultMybatisMappingManager()
        val id = MybatisMappingSchemaId("orders")
        manager.register(
            MybatisMappingDefinition(
                id = id,
                mapperTypes = setOf(OrderMapper::class.java),
            ),
        )

        val template = manager.prepare(id)

        assertEquals(id, template.definition.id)
        assertTrue(template.sqlSessionFactory.configuration.hasMapper(OrderMapper::class.java))
        val environment = template.sqlSessionFactory.configuration.environment
        assertEquals("orders", environment.id)
        assertFailsWith<UnsupportedOperationException> {
            environment.dataSource.connection
        }
        assertSame(template, manager.prepare(id))
    }

    @Test
    fun preparesXmlMapperLocations() {
        val manager = DefaultMybatisMappingManager()
        val id = MybatisMappingSchemaId("xml-orders")
        manager.register(
            MybatisMappingDefinition(
                id = id,
                mapperLocations = listOf(
                    MybatisMapperLocation(
                        id = "OrderXmlMapper.xml",
                        openStream = {
                            ByteArrayInputStream(
                                """
                                <?xml version="1.0" encoding="UTF-8" ?>
                                <!DOCTYPE mapper
                                  PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
                                  "https://mybatis.org/dtd/mybatis-3-mapper.dtd">
                                <mapper namespace="orders.xml">
                                  <select id="findName" resultType="string">
                                    select name from orders where id = #{id}
                                  </select>
                                </mapper>
                                """.trimIndent().toByteArray(),
                            )
                        },
                    ),
                ),
            ),
        )

        val statement = manager.prepare(id)
            .sqlSessionFactory
            .configuration
            .getMappedStatement("orders.xml.findName")

        assertNotNull(statement)
    }

    @Test
    fun removesPreparedTemplateAndDefinition() {
        val manager = DefaultMybatisMappingManager()
        val id = MybatisMappingSchemaId("orders")
        manager.register(MybatisMappingDefinition(id = id, mapperTypes = setOf(OrderMapper::class.java)))
        manager.prepare(id)

        assertTrue(manager.remove(id))

        assertFailsWith<MybatisMappingNotFoundException> {
            manager.get(id)
        }
        assertFalse(manager.remove(id))
    }

    @Test
    fun closeDestroysAllMappings() {
        val manager = DefaultMybatisMappingManager()
        val first = MybatisMappingSchemaId("first")
        val second = MybatisMappingSchemaId("second")
        manager.register(MybatisMappingDefinition(id = first))
        manager.register(MybatisMappingDefinition(id = second))
        manager.prepare(first)

        manager.close()

        assertFailsWith<MybatisMappingNotFoundException> {
            manager.get(first)
        }
        assertFailsWith<MybatisMappingNotFoundException> {
            manager.prepare(second)
        }
    }

    private interface OrderMapper {
        @Select("select name from orders where id = #{id}")
        fun findName(id: Long): String
    }
}
