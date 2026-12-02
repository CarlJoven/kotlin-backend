-- Schema entry point. Runs every file below, in order.
--
-- `\ir` is psql's "include relative to this file", so this works directly:
--   psql -d mybackend -f src/main/resources/db/master.sql
-- The app reads the same list in DatabaseConfiguration and runs each file in order;
-- only `\ir` lines are executed there, so keep plain SQL out of this file.
--
-- Order matters: functions before the triggers that call them, users before the
-- tables that reference it, and every table before the triggers attached to it.
-- Every file is idempotent (CREATE OR REPLACE / IF NOT EXISTS), so re-runs are safe.
-- The auth, todo and utils schemas must already exist.

-- Functions
\ir functions/update_modified_column_with_override.sql
\ir functions/sync_deleted_at_with_is_deleted.sql

-- Tables
\ir tables/auth/users.sql
\ir tables/auth/refresh_tokens.sql
\ir tables/auth/password_reset_tokens.sql
\ir tables/auth/user_details.sql
\ir tables/auth/settings.sql
\ir tables/todo/notes.sql

-- Triggers
\ir triggers/update_modtime.sql
\ir triggers/sync_deleted_at.sql
