package com.swetcc.tx.narayana

import com.swetcc.data.core.DefaultResourceManager
import com.swetcc.data.jdbc.JdbcDataSourceKey
import com.swetcc.data.jdbc.JdbcDataSources
import com.swetcc.tx.core.DefaultTransactionManager
import com.swetcc.tx.jdbc.JdbcConnectionManager
import jakarta.transaction.Status
import java.io.PrintWriter
import java.lang.reflect.Proxy
import java.sql.Connection
import java.util.logging.Logger
import javax.sql.ConnectionEventListener
import javax.sql.DataSource
import javax.sql.StatementEventListener
import javax.sql.XAConnection
import javax.sql.XADataSource
import javax.transaction.xa.XAResource
import javax.transaction.xa.Xid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame

class NarayanaJdbcConnectionManagerTest {
    @Test
    fun usesOrdinaryDataSourceOutsideTransaction() {
        val resources = DefaultResourceManager()
        val key = JdbcDataSourceKey("main")
        val ordinary = RecordingDataSource()
        val xa = RecordingXaDataSource()
        resources.register(
            JdbcDataSources.builder()
                .register(key = key, dataSource = ordinary, xaDataSource = xa)
                .provider(),
        )
        val manager = NarayanaJdbcConnectionManager(
            resourceManager = resources,
            transactionManager = DefaultTransactionManager(),
            driverFactory = { RecordingNarayanaTransactionDriver() },
        )

        manager.getConnection(key)

        assertEquals(1, ordinary.openCount)
        assertEquals(0, xa.openCount)
    }

    @Test
    fun usesXaDataSourceInsideTransactionAndClosesXaConnectionAfterCompletion() {
        val resources = DefaultResourceManager()
        val key = JdbcDataSourceKey("main")
        val ordinary = RecordingDataSource()
        val xa = RecordingXaDataSource()
        resources.register(
            JdbcDataSources.builder()
                .register(key = key, dataSource = ordinary, xaDataSource = xa)
                .provider(),
        )
        val driver = RecordingNarayanaTransactionDriver()
        val transactionManager = DefaultTransactionManager(
            coordinatorFactory = NarayanaTransactionCoordinatorFactory(driverFactory = { driver }),
        )
        val manager: JdbcConnectionManager = NarayanaJdbcConnectionManager(
            resourceManager = resources,
            transactionManager = transactionManager,
            driverFactory = { driver },
        )

        transactionManager.transaction {
            val first = manager.getConnection(key)
            val second = manager.getConnection(key)

            assertSame(first, second)
            assertFalse(first.autoCommit)
        }

        assertEquals(0, ordinary.openCount)
        assertEquals(1, xa.openCount)
        assertEquals(1, driver.enlistedResources.size)
        assertEquals(1, driver.commitCount)
        assertEquals(1, xa.closeCount)
    }

    @Test
    fun failsClearlyWhenTransactionalResourceHasNoXaDataSource() {
        val resources = DefaultResourceManager()
        val key = JdbcDataSourceKey("main")
        resources.register(
            JdbcDataSources.builder()
                .register(key, RecordingDataSource())
                .provider(),
        )
        val driver = RecordingNarayanaTransactionDriver()
        val transactionManager = DefaultTransactionManager(
            coordinatorFactory = NarayanaTransactionCoordinatorFactory(driverFactory = { driver }),
        )
        val manager = NarayanaJdbcConnectionManager(
            resourceManager = resources,
            transactionManager = transactionManager,
            driverFactory = { driver },
        )

        assertFailsWith<NarayanaXaResourceUnavailableException> {
            transactionManager.transaction {
                manager.getConnection(key)
            }
        }
    }

    private class RecordingDataSource : DataSource {
        var openCount: Int = 0

        override fun getConnection(): Connection {
            openCount += 1
            return recordingConnection()
        }

        override fun getConnection(username: String?, password: String?): Connection =
            getConnection()

        override fun getLogWriter(): PrintWriter? = null

        override fun setLogWriter(out: PrintWriter?) {
        }

        override fun setLoginTimeout(seconds: Int) {
        }

        override fun getLoginTimeout(): Int = 0

        override fun getParentLogger(): Logger = Logger.getGlobal()

        override fun <T : Any?> unwrap(iface: Class<T>?): T? = null

        override fun isWrapperFor(iface: Class<*>?): Boolean = false
    }

    private class RecordingXaDataSource : XADataSource {
        var openCount: Int = 0
        var closeCount: Int = 0

        override fun getXAConnection(): XAConnection {
            openCount += 1
            return RecordingXaConnection(
                connection = recordingConnection(),
                close = { closeCount += 1 },
            )
        }

        override fun getXAConnection(user: String?, password: String?): XAConnection =
            getXAConnection()

        override fun getLogWriter(): PrintWriter? = null

        override fun setLogWriter(out: PrintWriter?) {
        }

        override fun setLoginTimeout(seconds: Int) {
        }

        override fun getLoginTimeout(): Int = 0

        override fun getParentLogger(): Logger = Logger.getGlobal()
    }

    private class RecordingXaConnection(
        private val connection: Connection,
        private val close: () -> Unit,
    ) : XAConnection {
        override fun getConnection(): Connection = connection

        override fun getXAResource(): XAResource = RecordingXaResource

        override fun close() {
            close.invoke()
        }

        override fun addConnectionEventListener(listener: ConnectionEventListener?) {
        }

        override fun removeConnectionEventListener(listener: ConnectionEventListener?) {
        }

        override fun addStatementEventListener(listener: StatementEventListener?) {
        }

        override fun removeStatementEventListener(listener: StatementEventListener?) {
        }
    }

    private object RecordingXaResource : XAResource {
        override fun commit(xid: Xid?, onePhase: Boolean) {
        }

        override fun end(xid: Xid?, flags: Int) {
        }

        override fun forget(xid: Xid?) {
        }

        override fun getTransactionTimeout(): Int = 0

        override fun isSameRM(xares: XAResource?): Boolean = xares === this

        override fun prepare(xid: Xid?): Int = XAResource.XA_OK

        override fun recover(flag: Int): Array<Xid> = emptyArray()

        override fun rollback(xid: Xid?) {
        }

        override fun setTransactionTimeout(seconds: Int): Boolean = true

        override fun start(xid: Xid?, flags: Int) {
        }
    }
}

internal class RecordingNarayanaTransactionDriver(
    private val events: MutableList<String> = mutableListOf(),
) : NarayanaTransactionDriver {
    val enlistedResources: MutableList<XAResource> = mutableListOf()
    var commitCount: Int = 0
    var rollbackCount: Int = 0
    private var status: Int = Status.STATUS_ACTIVE

    override fun begin(timeoutSeconds: Int?) {
        events += "driver.begin:$timeoutSeconds"
        status = Status.STATUS_ACTIVE
    }

    override fun enlistResource(resource: XAResource): Boolean {
        enlistedResources += resource
        return true
    }

    override fun commit() {
        events += "driver.commit"
        commitCount += 1
        status = Status.STATUS_COMMITTED
    }

    override fun rollback() {
        events += "driver.rollback"
        rollbackCount += 1
        status = Status.STATUS_ROLLEDBACK
    }

    override fun status(): Int = status
}

private fun recordingConnection(): Connection {
    var autoCommit = true
    return Proxy.newProxyInstance(
        Connection::class.java.classLoader,
        arrayOf(Connection::class.java),
    ) { _, method, args ->
        when (method.name) {
            "getAutoCommit" -> autoCommit
            "setAutoCommit" -> {
                autoCommit = args?.get(0) as Boolean
                Unit
            }
            "isClosed" -> false
            "isWrapperFor" -> false
            "unwrap" -> null
            else -> defaultValue(method.returnType)
        }
    } as Connection
}

private fun defaultValue(returnType: Class<*>): Any? =
    when {
        returnType == java.lang.Boolean.TYPE -> false
        returnType == java.lang.Integer.TYPE -> 0
        returnType == java.lang.Long.TYPE -> 0L
        returnType == java.lang.Double.TYPE -> 0.0
        returnType == java.lang.Float.TYPE -> 0f
        returnType == java.lang.Short.TYPE -> 0.toShort()
        returnType == java.lang.Byte.TYPE -> 0.toByte()
        returnType == java.lang.Character.TYPE -> '\u0000'
        returnType == java.lang.Void.TYPE -> Unit
        else -> null
    }
