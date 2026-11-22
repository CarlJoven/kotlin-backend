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
