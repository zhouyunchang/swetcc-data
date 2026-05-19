package com.swetcc.data.hibernate.core

import com.swetcc.data.hibernate.api.HibernateMappingDefinition
import com.swetcc.data.hibernate.api.HibernateMappingPrepareException
import com.swetcc.data.hibernate.api.HibernateMappingTemplate
import java.util.LinkedHashMap
import org.hibernate.boot.MetadataSources
import org.hibernate.boot.SessionFactoryBuilder
import org.hibernate.boot.registry.StandardServiceRegistryBuilder
import org.hibernate.cfg.JdbcSettings
import org.hibernate.engine.jdbc.connections.internal.UserSuppliedConnectionProviderImpl

public class HibernateSessionFactoryTemplateBuilder {
    public fun build(definition: HibernateMappingDefinition): HibernateMappingTemplate {
        val settings = LinkedHashMap<String, Any>(definition.properties)
        settings.putIfAbsent(JdbcSettings.CONNECTION_PROVIDER, UserSuppliedConnectionProviderImpl::class.java.name)
        settings.putIfAbsent(JdbcSettings.ALLOW_METADATA_ON_BOOT, false)

        val registry = StandardServiceRegistryBuilder()
            .applySettings(settings)
            .build()

        try {
            val metadataSources = MetadataSources(registry)
            definition.entityTypes.forEach { entityType ->
                metadataSources.addAnnotatedClass(entityType)
            }
            definition.metadataSourcesCustomizers.forEach { customizer ->
                customizer.customize(metadataSources)
            }
            val sessionFactoryBuilder: SessionFactoryBuilder =
                metadataSources.buildMetadata().sessionFactoryBuilder
            definition.sessionFactoryBuilderCustomizers.forEach { customizer ->
                customizer.customize(sessionFactoryBuilder)
            }
            return HibernateMappingTemplate(
                definition = definition,
                sessionFactory = sessionFactoryBuilder.build(),
            )
        } catch (error: Throwable) {
            StandardServiceRegistryBuilder.destroy(registry)
            throw HibernateMappingPrepareException(definition.id, error)
        }
    }
}
