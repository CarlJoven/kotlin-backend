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
