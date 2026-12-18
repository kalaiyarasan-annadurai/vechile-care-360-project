-- V3: Job Cards, Complaints, Inspections, Versioned Diagnoses, Repairs, Status History

CREATE TABLE job_cards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    job_card_number VARCHAR(40) NOT NULL,
    arrival_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    odometer_reading INT NOT NULL DEFAULT 0,
    fuel_level VARCHAR(30),
    vehicle_condition TEXT,
    existing_damage TEXT,
    initial_inspection_notes TEXT,
    assigned_mechanic_id UUID REFERENCES users(id),
    estimated_delivery_at TIMESTAMPTZ,
    estimate_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    approved_at TIMESTAMPTZ,
    approved_by_name VARCHAR(140),
    status VARCHAR(40) NOT NULL DEFAULT 'VEHICLE_RECEIVED',
    delivered_at TIMESTAMPTZ,
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_jobcard_org_number UNIQUE (organization_id, job_card_number)
);
CREATE INDEX idx_jobcards_org_branch_status ON job_cards(organization_id, branch_id, status);
CREATE INDEX idx_jobcards_vehicle ON job_cards(organization_id, vehicle_id);
CREATE INDEX idx_jobcards_mechanic ON job_cards(organization_id, assigned_mechanic_id);

CREATE TABLE job_card_complaints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    complaint_text TEXT NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    recorded_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE inspections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    inspector_id UUID REFERENCES users(id),
    findings TEXT NOT NULL,
    checklist_json TEXT,
    inspected_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE diagnoses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    version_number INT NOT NULL DEFAULT 1,
    parent_diagnosis_id UUID REFERENCES diagnoses(id),
    title VARCHAR(200) NOT NULL,
    details TEXT NOT NULL,
    confidence_status VARCHAR(20) NOT NULL DEFAULT 'SUSPECTED',
    diagnosed_by UUID REFERENCES users(id),
    diagnosed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_diagnoses_jobcard ON diagnoses(organization_id, job_card_id);

CREATE TABLE repair_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    diagnosis_id UUID REFERENCES diagnoses(id),
    mechanic_id UUID REFERENCES users(id),
    description TEXT NOT NULL,
    additional_findings TEXT,
    quality_check_notes TEXT,
    warranty_info VARCHAR(200),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE job_card_labour (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    service_id UUID REFERENCES services(id),
    description VARCHAR(200) NOT NULL,
    mechanic_id UUID REFERENCES users(id),
    hours NUMERIC(6,2) NOT NULL DEFAULT 1.00,
    unit_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    tax_rate NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    total_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE job_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    changed_by UUID REFERENCES users(id),
    remarks TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_job_status_history_jc ON job_status_history(job_card_id, changed_at);
