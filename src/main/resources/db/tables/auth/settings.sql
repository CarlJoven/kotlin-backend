CREATE TABLE IF NOT EXISTS auth.settings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_setting_id UUID UNIQUE NOT NULL,
    allow_location_tracking BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    version INT DEFAULT 0,
    user_id UUID UNIQUE NOT NULL,
    CONSTRAINT fk_settings_of_users FOREIGN KEY (user_id) REFERENCES auth.users (user_id) ON DELETE CASCADE
);
