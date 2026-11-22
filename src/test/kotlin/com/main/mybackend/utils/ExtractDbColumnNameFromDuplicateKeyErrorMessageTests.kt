package com.main.mybackend.utils

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExtractDbColumnNameFromDuplicateKeyErrorMessageTests {

    @Test
    fun `extracts column name from unique constraint violation`() {
        val message = """duplicate key value violates unique constraint "users_email_key""""

        assertEquals("email already exists", extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `works for other single-word columns`() {
        val message = """ERROR: duplicate key value violates unique constraint "users_username_key" Detail: ..."""

        assertEquals("username already exists", extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `keeps underscores in column names`() {
        val message = """duplicate key value violates unique constraint "users_first_name_key""""

        assertEquals("first_name already exists", extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `strips a table name that contains underscores when given`() {
        val message = """duplicate key value violates unique constraint "user_details_user_id_key""""

        assertEquals(
            "user_id already exists",
            extractDbColumnNameFromDuplicateKeyErrorMessage(message, tableName = "user_details"),
        )
    }

    @Test
    fun `prefers the Postgres key detail over the constraint name`() {
        val message = """duplicate key value violates unique constraint "user_details_user_id_key"
            |Detail: Key (user_id)=(42) already exists.""".trimMargin()

        assertEquals("user_id already exists", extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `ignores a quoted name that is not a unique key constraint`() {
        val message = """insert or update on table "notes" violates foreign key constraint "fk_notes_of_users""""

        assertEquals(message, extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `returns original message when no constraint name is found`() {
        val message = "connection refused"

        assertEquals(message, extractDbColumnNameFromDuplicateKeyErrorMessage(message))
    }

    @Test
    fun `returns null for null message`() {
        assertNull(extractDbColumnNameFromDuplicateKeyErrorMessage(null))
    }
}
