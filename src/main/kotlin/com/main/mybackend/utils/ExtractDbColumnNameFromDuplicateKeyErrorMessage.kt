package com.main.mybackend.utils

// Postgres detail line, e.g. `Key (first_name)=(john) already exists.`
private val keyDetailPattern = Regex("""Key \((\w+)\)=""")

// Default Postgres unique constraint name, e.g. `"users_first_name_key"`.
private val uniqueConstraintPattern = Regex(""""(\w+)_key"""")

/**
 * Turns a duplicate key error into `"<column> already exists"`, or returns [message]
 * unchanged if no column can be found.
 *
 * Constraint names are `<table>_<column>_key`, and both parts may contain underscores,
 * so pass [tableName] to strip the table prefix exactly. Without it, only the first
 * segment is treated as the table name.
 */
fun extractDbColumnNameFromDuplicateKeyErrorMessage(message: String?, tableName: String? = null): String? {
    if (message == null) return null

    val columnName = keyDetailPattern.find(message)?.groupValues?.get(1)
        ?: uniqueConstraintPattern.find(message)?.groupValues?.get(1)?.let { tableAndColumn ->
            val tablePrefix = tableName?.let { "${it}_" }

            if (tablePrefix != null && tableAndColumn.startsWith(tablePrefix)) {
                tableAndColumn.removePrefix(tablePrefix)
            } else {
                tableAndColumn.substringAfter("_", missingDelimiterValue = "")
            }
        }

    return if (columnName.isNullOrEmpty()) message else "$columnName already exists"
}
