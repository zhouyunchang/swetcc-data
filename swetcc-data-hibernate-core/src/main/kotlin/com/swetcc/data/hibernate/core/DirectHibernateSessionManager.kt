package com.swetcc.data.hibernate.core

import com.swetcc.data.core.ResourceKey
import com.swetcc.data.core.ResourceManager
import com.swetcc.data.hibernate.api.HibernateMappingManager
import com.swetcc.data.hibernate.api.HibernateMappingSchemaId
import com.swetcc.data.hibernate.api.HibernateSessionManager
import com.swetcc.data.hibernate.api.HibernateSessionOpenException
import com.swetcc.data.jdbc.JdbcDataSourceResource
import java.sql.Connection
import org.hibernate.Session
import org.hibernate.SessionFactory

public class DirectHibernateSessionManager(
    private val mappingManager: HibernateMappingManager,
    private val resourceManager: ResourceManager,
) : HibernateSessionManager {
    public override fun <T> withSession(
        mappingId: HibernateMappingSchemaId,
        resourceKey: ResourceKey,
        block: (Session) -> T,
    ): T {
        var connection: Connection? = null
        var session: Session? = null
        try {
            connection = openConnection(resourceKey)
            session = openSession(
                sessionFactory = mappingManager.prepare(mappingId).sessionFactory,
                connection = connection,
            )
        } catch (error: Throwable) {
            runCatching { session?.close() }
            runCatching { connection?.close() }
            throw HibernateSessionOpenException(mappingId = mappingId, resourceKey = resourceKey, cause = error)
        }

        var primaryFailure: Throwable? = null
        try {
            return block(session)
        } catch (error: Throwable) {
            primaryFailure = error
            throw error
        } finally {
            closeSessionAndConnection(
                session = session,
                connection = connection,
                primaryFailure = primaryFailure,
            )
        }
    }

    private fun openConnection(resourceKey: ResourceKey): Connection {
        val resource = resourceManager.resolve(resourceKey)
        val jdbcResource = resource as? JdbcDataSourceResource
            ?: throw IllegalStateException(
                "Resource '${resourceKey.id}' is ${resource::class.qualifiedName}, not ${JdbcDataSourceResource::class.qualifiedName}.",
            )
        return jdbcResource.dataSource.connection
    }

    private fun openSession(
        sessionFactory: SessionFactory,
        connection: Connection,
    ): Session =
        sessionFactory.withOptions()
            .connection(CloseSuppressingConnection.wrap(connection))
            .openSession()

    private fun closeSessionAndConnection(
        session: Session,
        connection: Connection,
        primaryFailure: Throwable?,
    ) {
        var closeFailure: Throwable? = null
        closeFailure = appendFailure(closeFailure, runCatching { session.close() }.exceptionOrNull())
        closeFailure = appendFailure(closeFailure, runCatching { connection.close() }.exceptionOrNull())
        if (primaryFailure == null) {
            closeFailure?.let { throw it }
        } else {
            closeFailure?.let(primaryFailure::addSuppressed)
        }
    }

    private fun appendFailure(primary: Throwable?, secondary: Throwable?): Throwable? =
        when {
            secondary == null -> primary
            primary == null -> secondary
            else -> primary.also { it.addSuppressed(secondary) }
        }
}
