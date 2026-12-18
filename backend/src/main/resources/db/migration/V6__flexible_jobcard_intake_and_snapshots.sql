-- V6: Flexible Job Card Intake, Customer/Vehicle Quick & Snapshot Support, Nullable Master Refs

ALTER TABLE customers
    ADD COLUMN IF NOT EXISTS is_incomplete BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE vehicles
    ALTER COLUMN customer_id DROP NOT NULL,
    ALTER COLUMN model_id DROP NOT NULL,
    ALTER COLUMN registration_number DROP NOT NULL,
    ALTER COLUMN registration_number_normalized DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS is_incomplete BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE vehicles DROP CONSTRAINT IF EXISTS uq_vehicle_org_reg;
DROP INDEX IF EXISTS uq_vehicle_org_reg_nonempty;
CREATE UNIQUE INDEX uq_vehicle_org_reg_nonempty
    ON vehicles(organization_id, registration_number_normalized)
    WHERE registration_number_normalized IS NOT NULL AND registration_number_normalized <> '';

ALTER TABLE job_cards
    ALTER COLUMN customer_id DROP NOT NULL,
    ALTER COLUMN vehicle_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS customer_name_snapshot VARCHAR(160),
    ADD COLUMN IF NOT EXISTS customer_mobile_snapshot VARCHAR(20),
    ADD COLUMN IF NOT EXISTS customer_alt_mobile_snapshot VARCHAR(20),
    ADD COLUMN IF NOT EXISTS customer_email_snapshot VARCHAR(160),
    ADD COLUMN IF NOT EXISTS customer_address_snapshot TEXT,
    ADD COLUMN IF NOT EXISTS customer_city_snapshot VARCHAR(80),
    ADD COLUMN IF NOT EXISTS customer_state_snapshot VARCHAR(80),
    ADD COLUMN IF NOT EXISTS customer_postal_code_snapshot VARCHAR(20),
    ADD COLUMN IF NOT EXISTS customer_notes_snapshot TEXT,
    ADD COLUMN IF NOT EXISTS vehicle_category_id UUID REFERENCES vehicle_categories(id),
    ADD COLUMN IF NOT EXISTS vehicle_brand_id UUID REFERENCES vehicle_brands(id),
    ADD COLUMN IF NOT EXISTS vehicle_model_id UUID REFERENCES vehicle_models(id),
    ADD COLUMN IF NOT EXISTS vehicle_category_snapshot VARCHAR(100),
    ADD COLUMN IF NOT EXISTS vehicle_brand_snapshot VARCHAR(100),
    ADD COLUMN IF NOT EXISTS vehicle_model_snapshot VARCHAR(120),
    ADD COLUMN IF NOT EXISTS vehicle_registration_snapshot VARCHAR(40),
    ADD COLUMN IF NOT EXISTS vehicle_registration_normalized VARCHAR(40),
    ADD COLUMN IF NOT EXISTS vehicle_variant_snapshot VARCHAR(80),
    ADD COLUMN IF NOT EXISTS vehicle_year_snapshot INT,
    ADD COLUMN IF NOT EXISTS vehicle_fuel_type_snapshot VARCHAR(30),
    ADD COLUMN IF NOT EXISTS vehicle_colour_snapshot VARCHAR(40),
    ADD COLUMN IF NOT EXISTS vehicle_vin_snapshot VARCHAR(60),
    ADD COLUMN IF NOT EXISTS vehicle_engine_snapshot VARCHAR(60),
    ADD COLUMN IF NOT EXISTS ownership_mismatch_override BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS ownership_mismatch_reason TEXT,
    ADD COLUMN IF NOT EXISTS service_type_id UUID REFERENCES services(id),
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(120);

CREATE UNIQUE INDEX IF NOT EXISTS uq_jobcard_idempotency
    ON job_cards(organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_jobcards_reg_norm
    ON job_cards(organization_id, vehicle_registration_normalized);

CREATE INDEX IF NOT EXISTS idx_jobcards_cust_mobile
    ON job_cards(organization_id, customer_mobile_snapshot);

-- Backfill snapshots on existing job_cards if any exist
UPDATE job_cards jc
SET customer_name_snapshot = COALESCE(jc.customer_name_snapshot, c.full_name),
    customer_mobile_snapshot = COALESCE(jc.customer_mobile_snapshot, c.primary_mobile)
FROM customers c
WHERE jc.customer_id = c.id AND jc.customer_name_snapshot IS NULL;

UPDATE job_cards jc
SET vehicle_category_id = COALESCE(jc.vehicle_category_id, v.category_id),
    vehicle_brand_id = COALESCE(jc.vehicle_brand_id, v.brand_id),
    vehicle_model_id = COALESCE(jc.vehicle_model_id, v.model_id),
    vehicle_category_snapshot = COALESCE(jc.vehicle_category_snapshot, vc.name),
    vehicle_brand_snapshot = COALESCE(jc.vehicle_brand_snapshot, vb.name),
    vehicle_model_snapshot = COALESCE(jc.vehicle_model_snapshot, vm.name),
    vehicle_registration_snapshot = COALESCE(jc.vehicle_registration_snapshot, v.registration_number),
    vehicle_registration_normalized = COALESCE(jc.vehicle_registration_normalized, v.registration_number_normalized)
FROM vehicles v
LEFT JOIN vehicle_categories vc ON vc.id = v.category_id
LEFT JOIN vehicle_brands vb ON vb.id = v.brand_id
LEFT JOIN vehicle_models vm ON vm.id = v.model_id
WHERE jc.vehicle_id = v.id AND jc.vehicle_brand_snapshot IS NULL;

-- Allow estimates for job-card-only customers/vehicles as well
ALTER TABLE estimates
    ALTER COLUMN customer_id DROP NOT NULL,
    ALTER COLUMN vehicle_id DROP NOT NULL;
