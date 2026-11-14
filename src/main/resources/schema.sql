-- Create a reusable trigger function to handle the updated_at column
CREATE OR REPLACE FUNCTION utils.update_modified_column_with_override () RETURNS TRIGGER AS $$
BEGIN
    -- Check if the user manually passed a NEW updated_at value that is different
    -- from the existing OLD value in the database.
    IF NEW.updated_at IS NOT DISTINCT FROM OLD.updated_at THEN
        -- If they didn't change it manually, auto-bump it to the current time
        NEW.updated_at = NOW();
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Create a reusable trigger function to keep deleted_at in sync with is_deleted (soft delete)
CREATE OR REPLACE FUNCTION utils.sync_deleted_at_with_is_deleted () RETURNS TRIGGER AS $$
BEGIN
    IF NEW.is_deleted THEN
        -- Soft-deleted: stamp the time, unless the caller passed their own deleted_at
        IF NEW.deleted_at IS NOT DISTINCT FROM OLD.deleted_at OR NEW.deleted_at IS NULL THEN
            NEW.deleted_at = NOW();
        END IF;
    ELSE
        -- Restored: clear the deletion timestamp
        NEW.deleted_at = NULL;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TABLE IF NOT EXISTS auth.users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id UUID UNIQUE NOT NULL,
    username VARCHAR(255) UNIQUE NOT NULL,
    email VARCHAR(255) UNIQUE NOT NULL,
    first_name VARCHAR(255) NOT NULL,
    middle_name VARCHAR(255),
    last_name VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS auth.user_details (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_detail_id UUID UNIQUE NOT NULL,
    age SMALLINT DEFAULT 0,
    birth_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    user_id UUID UNIQUE NOT NULL,
    CONSTRAINT fk_user_details_of_users FOREIGN KEY (user_id) REFERENCES auth.users (user_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS auth.settings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_setting_id UUID UNIQUE NOT NULL,
    allow_location_tracking BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    user_id UUID UNIQUE NOT NULL,
    CONSTRAINT fk_settings_of_users FOREIGN KEY (user_id) REFERENCES auth.users (user_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS todo.notes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    note_id UUID UNIQUE NOT NULL,
    sort_order INT,
    note_text TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    user_id UUID NOT NULL,
    CONSTRAINT fk_notes_of_users FOREIGN KEY (user_id) REFERENCES auth.users (user_id) ON DELETE CASCADE
);

-- Attach the trigger to the table
DO $$
DECLARE
    -- 1. Create and initialize your list of string values
    list_of_names TEXT[] := ARRAY['update_users_modtime', 'update_user_details_modtime', 'update_settings_modtime', 'update_notes_modtime'];
    -- regclass (not TEXT) so schema-qualified names are resolved and quoted correctly;
    -- %I on 'auth.users' would produce "auth.users", a single identifier containing a dot.
    list_of_tables REGCLASS[] := ARRAY['auth.users', 'auth.user_details', 'auth.settings', 'todo.notes'];
    idx INT;
BEGIN
    -- 2. Loop through each item in the list
    FOR idx IN array_lower(list_of_tables, 1) .. array_upper(list_of_tables, 1) LOOP
        -- %I quotes the trigger name; %s on a regclass emits an already-quoted schema.table
        EXECUTE format('CREATE OR REPLACE TRIGGER %I BEFORE UPDATE ON %s FOR EACH ROW EXECUTE FUNCTION utils.update_modified_column_with_override ()', list_of_names[idx], list_of_tables[idx]);

        RAISE NOTICE 'Trigger % created successfully.', list_of_names[idx];
    END LOOP;
END $$;

-- Attach the soft-delete trigger to the table
DO $$
DECLARE
    list_of_names TEXT[] := ARRAY['sync_users_deleted_at', 'sync_user_details_deleted_at', 'sync_settings_deleted_at', 'sync_notes_deleted_at'];
    list_of_tables REGCLASS[] := ARRAY['auth.users', 'auth.user_details', 'auth.settings', 'todo.notes'];
    idx INT;
BEGIN
    FOR idx IN array_lower(list_of_tables, 1) .. array_upper(list_of_tables, 1) LOOP
        -- UPDATE OF is_deleted fires only when is_deleted is in the SET list;
        -- the WHEN clause skips updates that don't actually change its value.
        EXECUTE format('CREATE OR REPLACE TRIGGER %I BEFORE UPDATE OF is_deleted ON %s FOR EACH ROW WHEN (OLD.is_deleted IS DISTINCT FROM NEW.is_deleted) EXECUTE FUNCTION utils.sync_deleted_at_with_is_deleted ()', list_of_names[idx], list_of_tables[idx]);

        RAISE NOTICE 'Trigger % created successfully.', list_of_names[idx];
    END LOOP;
END $$;
