CREATE TABLE IF NOT EXISTS auth.user_details (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_detail_id UUID UNIQUE NOT NULL,
    age SMALLINT DEFAULT 0,
    birth_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ DEFAULT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    version INT NOT NULL DEFAULT 0,
    user_id UUID UNIQUE NOT NULL,
    CONSTRAINT fk_user_details_of_users FOREIGN KEY (user_id) REFERENCES auth.users (user_id) ON DELETE CASCADE
);
