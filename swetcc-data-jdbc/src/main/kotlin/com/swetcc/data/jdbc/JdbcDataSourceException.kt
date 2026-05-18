package com.swetcc.data.jdbc

import com.swetcc.data.core.ResourceException

public open class JdbcDataSourceException(
    message: String,
    cause: Throwable? = null,
) : ResourceException(message = message, cause = cause)

public class JdbcDataSourceNotFoundException(
    key: JdbcDataSourceKey,
    registeredKeys: Set<JdbcDataSourceKey>,
) : JdbcDataSourceException(
    "JDBC DataSource '${key.id}' is not registered. Registered JDBC DataSource keys: ${registeredKeys.describeIds()}.",
)

public class DuplicateJdbcDataSourceRegistrationException(
    key: JdbcDataSourceKey,
) : JdbcDataSourceException("JDBC DataSource '${key.id}' is already registered.")

public class JdbcDataSourceCloseException(
    key: JdbcDataSourceKey,
    cause: Throwable,
) : JdbcDataSourceException(
    message = "Failed to close JDBC DataSource '${key.id}'.",
    cause = cause,
)

private fun Set<JdbcDataSourceKey>.describeIds(): String =
    if (isEmpty()) {
        "<none>"
    } else {
        joinToString(separator = ", ") { "'${it.id}'" }
    }
