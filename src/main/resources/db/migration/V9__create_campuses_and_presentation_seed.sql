CREATE TABLE IF NOT EXISTS campus.campuses (
    id UUID PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'GHS',
    center_lat DOUBLE PRECISION NOT NULL,
    center_lng DOUBLE PRECISION NOT NULL,
    platform_cut_bps INTEGER NOT NULL DEFAULT 1500 CHECK (platform_cut_bps BETWEEN 0 AND 10000),
    runner_cash_credit_limit_pesewas INTEGER NOT NULL DEFAULT 1000 CHECK (runner_cash_credit_limit_pesewas >= 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO campus.campuses (
    id, code, name, currency, center_lat, center_lng, platform_cut_bps, runner_cash_credit_limit_pesewas, active
) VALUES (
    '00000000-0000-4000-8000-000000000001',
    'UG',
    'University of Ghana',
    'GHS',
    5.6500,
    -0.1968,
    1500,
    1000,
    TRUE
)
ON CONFLICT (code) DO NOTHING;
