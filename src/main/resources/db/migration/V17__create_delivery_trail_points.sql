-- V17: PostGIS GPS audit trail points for dispatched deliveries
CREATE SCHEMA IF NOT EXISTS dispatch;

CREATE TABLE IF NOT EXISTS dispatch.delivery_trail_points (
    id UUID PRIMARY KEY,
    delivery_request_id UUID NOT NULL,
    runner_user_id UUID NOT NULL,
    latitude DECIMAL(9, 6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DECIMAL(9, 6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    location GEOMETRY(Point, 4326) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_delivery_trail_points_delivery_time
    ON dispatch.delivery_trail_points (delivery_request_id, recorded_at DESC);

CREATE INDEX IF NOT EXISTS idx_delivery_trail_points_location_gist
    ON dispatch.delivery_trail_points
    USING GIST (location);
