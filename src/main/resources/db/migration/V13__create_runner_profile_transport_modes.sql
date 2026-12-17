CREATE SCHEMA IF NOT EXISTS dispatch;

CREATE TABLE IF NOT EXISTS dispatch.runner_profiles (
    user_id UUID PRIMARY KEY,
    campus_id UUID NOT NULL,
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    latitude DECIMAL(9, 6),
    longitude DECIMAL(9, 6),
    location_updated_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE dispatch.runner_profiles ADD COLUMN IF NOT EXISTS is_online BOOLEAN NOT NULL DEFAULT FALSE,
ADD COLUMN IF NOT EXISTS latitude DECIMAL(9, 6),
ADD COLUMN IF NOT EXISTS longitude DECIMAL(9, 6),
ADD COLUMN IF NOT EXISTS location_updated_at TIMESTAMPTZ,
ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0,
ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE TABLE IF NOT EXISTS dispatch.runner_profile_transport_modes (
    runner_user_id UUID NOT NULL REFERENCES dispatch.runner_profiles(user_id) ON DELETE CASCADE,
    transport_mode VARCHAR(20) NOT NULL,
    PRIMARY KEY (runner_user_id, transport_mode)
);