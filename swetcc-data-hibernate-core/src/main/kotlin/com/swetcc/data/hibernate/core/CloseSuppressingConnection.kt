package com.swetcc.data.hibernate.core

import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.sql.Connection

internal object CloseSuppressingConnection {
    fun wrap(connection: Connection): Connection =
        Proxy.newProxyInstance(
            Connection::class.java.classLoader,
            arrayOf(Connection::class.java),
        ) { _, method, args ->
            if (method.name == "close") {
                Unit
            } else {
                try {
                    method.invoke(connection, *(args ?: emptyArray()))
                } catch (error: InvocationTargetException) {
                    throw error.targetException
                }
            }
        } as Connection
}
