-- V15: Audit fixes — assigned runner tracking, wider Spring Modulith event payload column, Ghana hub safety
ALTER TABLE delivery.delivery_requests
    ADD COLUMN IF NOT EXISTS assigned_runner_user_id UUID;

CREATE INDEX IF NOT EXISTS idx_delivery_requests_assigned_runner
    ON delivery.delivery_requests (assigned_runner_user_id, updated_at DESC);

-- Spring Modulith JSON-serialized domain events exceed VARCHAR(255) on DeliveryReadyForDispatchEvent
ALTER TABLE public.event_publication
    ALTER COLUMN serialized_event TYPE TEXT;

ALTER TABLE public.event_publication_archive
    ALTER COLUMN serialized_event TYPE TEXT;

-- Ensure at least one Ghana National hub + active zone exist even on fresh environments
INSERT INTO campus.campuses (
    id, code, name, currency, center_lat, center_lng, platform_cut_bps, runner_cash_credit_limit_pesewas, active
) VALUES (
    '00000000-0000-4000-8000-000000000001',
    'GH',
    'Ghana National',
    'GHS',
    5.603700,
    -0.187000,
    1500,
    1000,
    TRUE
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO campus.campus_zones (id, campus_id, code, name, base_fee_pesewas, active)
SELECT '10000000-0000-4000-8000-000000000001', c.id, 'CENTRAL', 'Ghana National Zone', 800, TRUE
FROM campus.campuses c
WHERE c.code = 'GH'
ON CONFLICT (campus_id, code) DO NOTHING;
