package com.swetcc.data.mybatis.core

import com.swetcc.data.mybatis.api.DuplicateMybatisMappingException
import com.swetcc.data.mybatis.api.MybatisMappingDefinition
import com.swetcc.data.mybatis.api.MybatisMappingManager
import com.swetcc.data.mybatis.api.MybatisMappingNotFoundException
import com.swetcc.data.mybatis.api.MybatisMappingSchemaId
import com.swetcc.data.mybatis.api.MybatisMappingTemplate
import java.util.concurrent.ConcurrentHashMap

public class DefaultMybatisMappingManager(
    private val templateFactory: MybatisTemplateFactoryBuilder = MybatisTemplateFactoryBuilder(),
) : MybatisMappingManager {
    private val definitions = ConcurrentHashMap<MybatisMappingSchemaId, MybatisMappingDefinition>()
    private val templates = ConcurrentHashMap<MybatisMappingSchemaId, MybatisMappingTemplate>()

    override fun register(definition: MybatisMappingDefinition) {
        val previous = definitions.putIfAbsent(definition.id, definition)
        if (previous != null) {
            throw DuplicateMybatisMappingException(definition.id)
        }
    }

    override fun get(id: MybatisMappingSchemaId): MybatisMappingDefinition =
        definitions[id] ?: throw MybatisMappingNotFoundException(id)

    override fun prepare(id: MybatisMappingSchemaId): MybatisMappingTemplate =
        templates.computeIfAbsent(id) {
            templateFactory.build(get(id))
        }

    override fun remove(id: MybatisMappingSchemaId): Boolean {
        templates.remove(id)
        return definitions.remove(id) != null
    }

    override fun close() {
        templates.clear()
        definitions.clear()
    }
}
