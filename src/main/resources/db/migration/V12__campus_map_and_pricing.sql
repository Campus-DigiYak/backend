CREATE TABLE IF NOT EXISTS campus.campus_zones (
    id UUID PRIMARY KEY,
    campus_id UUID NOT NULL REFERENCES campus.campuses(id) ON DELETE CASCADE,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(120) NOT NULL,
    base_fee_pesewas BIGINT NOT NULL DEFAULT 300 CHECK (base_fee_pesewas > 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (campus_id, code)
);

CREATE TABLE IF NOT EXISTS campus.campus_landmarks (
    id UUID PRIMARY KEY,
    campus_id UUID NOT NULL REFERENCES campus.campuses(id) ON DELETE CASCADE,
    zone_id UUID NOT NULL REFERENCES campus.campus_zones(id),
    name VARCHAR(150) NOT NULL,
    category VARCHAR(32) NOT NULL,
    latitude DECIMAL(9,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DECIMAL(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    instructions_hint VARCHAR(255),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (campus_id, name)
);

CREATE INDEX IF NOT EXISTS idx_campus_landmarks_campus_zone
    ON campus.campus_landmarks (campus_id, zone_id, active);

CREATE TABLE IF NOT EXISTS campus.zone_fee_rules (
    id UUID PRIMARY KEY,
    campus_id UUID NOT NULL REFERENCES campus.campuses(id) ON DELETE CASCADE,
    from_zone_id UUID NOT NULL REFERENCES campus.campus_zones(id) ON DELETE CASCADE,
    to_zone_id UUID NOT NULL REFERENCES campus.campus_zones(id) ON DELETE CASCADE,
    delivery_fee_pesewas BIGINT NOT NULL CHECK (delivery_fee_pesewas > 0),
    estimated_walk_minutes INTEGER NOT NULL CHECK (estimated_walk_minutes > 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (campus_id, from_zone_id, to_zone_id)
);

INSERT INTO campus.campus_zones (id, campus_id, code, name, base_fee_pesewas)
SELECT '10000000-0000-4000-8000-000000000001', id, 'CENTRAL', 'Central Campus', 300
FROM campus.campuses WHERE code = 'UG'
ON CONFLICT (campus_id, code) DO NOTHING;

INSERT INTO campus.campus_landmarks (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint)
SELECT seed.id, c.id, z.id, seed.name, seed.category, seed.latitude, seed.longitude, seed.instructions_hint
FROM campus.campuses c
JOIN campus.campus_zones z ON z.campus_id = c.id AND z.code = 'CENTRAL'
CROSS JOIN (VALUES
    ('20000000-0000-4000-8000-000000000001'::UUID, 'University of Ghana Main Gate', 'CAMPUS_GATE', 5.650700, -0.187000, 'Meet at the main entrance'),
    ('20000000-0000-4000-8000-000000000002'::UUID, 'University of Ghana Library', 'LIBRARY', 5.650900, -0.196500, 'Use the main library entrance'),
    ('20000000-0000-4000-8000-000000000003'::UUID, 'University of Ghana Night Market', 'FOOD_COURT', 5.651300, -0.199300, 'Meet beside the food stalls'),
    ('20000000-0000-4000-8000-000000000004'::UUID, 'Legon Hall', 'HOSTEL', 5.653000, -0.199700, 'Meet at the hall entrance'),
    ('20000000-0000-4000-8000-000000000005'::UUID, 'Balme Library', 'LIBRARY', 5.650100, -0.196100, 'Meet at the front steps')
) AS seed(id, name, category, latitude, longitude, instructions_hint)
WHERE c.code = 'UG'
ON CONFLICT (campus_id, name) DO NOTHING;

INSERT INTO campus.zone_fee_rules (id, campus_id, from_zone_id, to_zone_id, delivery_fee_pesewas, estimated_walk_minutes)
SELECT gen_random_uuid(), z1.campus_id, z1.id, z2.id, 350, 8
FROM campus.campus_zones z1
JOIN campus.campus_zones z2 ON z2.campus_id = z1.campus_id
WHERE z1.code = 'CENTRAL' AND z2.code = 'CENTRAL'
ON CONFLICT (campus_id, from_zone_id, to_zone_id) DO NOTHING;
