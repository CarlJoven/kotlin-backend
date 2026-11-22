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
