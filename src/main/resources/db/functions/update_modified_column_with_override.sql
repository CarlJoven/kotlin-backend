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
