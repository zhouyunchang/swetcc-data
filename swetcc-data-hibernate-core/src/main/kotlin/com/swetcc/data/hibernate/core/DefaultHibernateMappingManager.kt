package com.swetcc.data.hibernate.core

import com.swetcc.data.hibernate.api.DuplicateHibernateMappingException
import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.api.HibernateMappingManager
import com.swetcc.data.hibernate.api.HibernateMappingNotFoundException
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.hibernate.api.HibernateMappingTemplate
import java.util.concurrent.ConcurrentHashMap

public class DefaultHibernateMappingManager(
    private val templateBuilder: HibernateSessionFactoryTemplateBuilder = HibernateSessionFactoryTemplateBuilder(),
) : HibernateMappingManager {
    private val definitions = ConcurrentHashMap<HibernateMappingSchemaId, HibernateMappingDefinition>()
    private val templates = ConcurrentHashMap<HibernateMappingSchemaId, HibernateMappingTemplate>()

    override fun register(definition: HibernateMappingDefinition) {
        val previous = definitions.putIfAbsent(definition.id, definition)
        if (previous != null) {
            throw DuplicateHibernateMappingException(definition.id)
        }
    }

    override fun get(id: HibernateMappingSchemaId): HibernateMappingDefinition =
        definitions[id] ?: throw HibernateMappingNotFoundException(id)

    override fun prepare(id: HibernateMappingSchemaId): HibernateMappingTemplate =
        templates.computeIfAbsent(id) {
            templateBuilder.build(get(id))
        }

    override fun remove(id: HibernateMappingSchemaId): Boolean {
        templates.remove(id)?.sessionFactory?.close()
        return definitions.remove(id) != null
    }

    override fun close() {
        templates.values.forEach { template ->
            runCatching { template.sessionFactory.close() }
        }
        templates.clear()
        definitions.clear()
    }
}
