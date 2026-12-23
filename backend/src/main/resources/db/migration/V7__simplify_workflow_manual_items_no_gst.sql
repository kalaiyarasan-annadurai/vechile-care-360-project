-- V7: Simplify job card workflow, manual spare/work items, completion checkboxes, optional mobile, no automatic GST

-- Allow optional mobile number on customers without unique-constraint collision on NULL/empty
ALTER TABLE customers
    ALTER COLUMN primary_mobile DROP NOT NULL;

ALTER TABLE customers DROP CONSTRAINT IF EXISTS uq_customer_org_mobile;
DROP INDEX IF EXISTS uq_customer_org_mobile_nonempty;
CREATE UNIQUE INDEX uq_customer_org_mobile_nonempty
    ON customers(organization_id, primary_mobile)
    WHERE primary_mobile IS NOT NULL AND primary_mobile <> '';

-- Completion tracking on customer complaints
ALTER TABLE job_card_complaints
    ADD COLUMN IF NOT EXISTS is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS completed_at TIMESTAMPTZ;

-- Manual spare parts (nullable spare_part_id), completion tracking, zero default tax
ALTER TABLE job_card_parts
    ALTER COLUMN spare_part_id DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS completed_at TIMESTAMPTZ;

ALTER TABLE job_card_parts ALTER COLUMN tax_rate SET DEFAULT 0.00;

-- Work category (LABOUR, WELDING, ENGINEERING), completion tracking, zero default tax
ALTER TABLE job_card_labour
    ADD COLUMN IF NOT EXISTS work_category VARCHAR(30) NOT NULL DEFAULT 'LABOUR',
    ADD COLUMN IF NOT EXISTS is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS completed_at TIMESTAMPTZ;

ALTER TABLE job_card_labour ALTER COLUMN tax_rate SET DEFAULT 0.00;

-- Remove automatic 18% GST defaults on billing and wash tables
ALTER TABLE wash_bookings ALTER COLUMN tax_rate SET DEFAULT 0.00;
ALTER TABLE estimate_items ALTER COLUMN tax_rate SET DEFAULT 0.00;
ALTER TABLE invoice_items ALTER COLUMN tax_rate SET DEFAULT 0.00;
ALTER TABLE invoices ALTER COLUMN invoice_type SET DEFAULT 'NON_GST_BILL';
