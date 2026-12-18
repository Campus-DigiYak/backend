-- Replace University of Ghana campus branding and landmarks with Ghana-wide hubs
UPDATE campus.campuses
SET name = 'Ghana National',
    code = 'GH',
    center_lat = 5.603700,
    center_lng = -0.187000
WHERE code = 'UG' OR name ILIKE '%University of Ghana%';

-- Update existing landmarks to Ghana-wide hubs and add major Ghana locations
UPDATE campus.campus_landmarks
SET name = 'Accra Central (Makola)',
    category = 'LANDMARK',
    latitude = 5.548600,
    longitude = -0.207400,
    instructions_hint = 'Meet at Makola Market main junction'
WHERE id = '20000000-0000-4000-8000-000000000001'::UUID;

UPDATE campus.campus_landmarks
SET name = 'East Legon (A&C Mall)',
    category = 'LANDMARK',
    latitude = 5.635800,
    longitude = -0.155800,
    instructions_hint = 'Meet at A&C Mall main entrance'
WHERE id = '20000000-0000-4000-8000-000000000002'::UUID;

UPDATE campus.campus_landmarks
SET name = 'Osu Oxford Street',
    category = 'LANDMARK',
    latitude = 5.556000,
    longitude = -0.182000,
    instructions_hint = 'Meet beside Osu Night Market / Oxford Street'
WHERE id = '20000000-0000-4000-8000-000000000003'::UUID;

UPDATE campus.campus_landmarks
SET name = 'Kwame Nkrumah Circle',
    category = 'LANDMARK',
    latitude = 5.571700,
    longitude = -0.214800,
    instructions_hint = 'Meet at Circle interchange taxi rank'
WHERE id = '20000000-0000-4000-8000-000000000004'::UUID;

UPDATE campus.campus_landmarks
SET name = 'Tema Community 1',
    category = 'LANDMARK',
    latitude = 5.669800,
    longitude = -0.016600,
    instructions_hint = 'Meet at Tema Community 1 Market'
WHERE id = '20000000-0000-4000-8000-000000000005'::UUID;

INSERT INTO campus.campus_landmarks (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint, active)
SELECT
    '20000000-0000-4000-8000-000000000006'::UUID,
    c.id,
    z.id,
    'Kumasi Adum',
    'LANDMARK',
    6.688500,
    -1.624400,
    'Meet at Adum Central Post Office',
    TRUE
FROM campus.campuses c
JOIN campus.campus_zones z ON z.campus_id = c.id
WHERE c.code = 'GH'
LIMIT 1
ON CONFLICT (id) DO NOTHING;

INSERT INTO campus.campus_landmarks (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint, active)
SELECT
    '20000000-0000-4000-8000-000000000007'::UUID,
    c.id,
    z.id,
    'Takoradi Market Circle',
    'LANDMARK',
    4.896700,
    -1.758100,
    'Meet at Takoradi Market Circle',
    TRUE
FROM campus.campuses c
JOIN campus.campus_zones z ON z.campus_id = c.id
WHERE c.code = 'GH'
LIMIT 1
ON CONFLICT (id) DO NOTHING;

INSERT INTO campus.campus_landmarks (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint, active)
SELECT
    '20000000-0000-4000-8000-000000000008'::UUID,
    c.id,
    z.id,
    'Cape Coast Castle / Town',
    'LANDMARK',
    5.105300,
    -1.246600,
    'Meet at Cape Coast Central',
    TRUE
FROM campus.campuses c
JOIN campus.campus_zones z ON z.campus_id = c.id
WHERE c.code = 'GH'
LIMIT 1
ON CONFLICT (id) DO NOTHING;

INSERT INTO campus.campus_landmarks (id, campus_id, zone_id, name, category, latitude, longitude, instructions_hint, active)
SELECT
    '20000000-0000-4000-8000-000000000009'::UUID,
    c.id,
    z.id,
    'Tamale Central Market',
    'LANDMARK',
    9.403400,
    -0.842400,
    'Meet at Tamale Central',
    TRUE
FROM campus.campuses c
JOIN campus.campus_zones z ON z.campus_id = c.id
WHERE c.code = 'GH'
LIMIT 1
ON CONFLICT (id) DO NOTHING;
