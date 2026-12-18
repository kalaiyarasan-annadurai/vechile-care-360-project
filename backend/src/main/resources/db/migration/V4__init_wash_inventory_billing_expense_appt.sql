-- V4: Water Wash, Inventory, Billing, Payments, Expenses, Appointments

CREATE TABLE wash_services (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    vehicle_category_id UUID REFERENCES vehicle_categories(id),
    tax_config_id UUID REFERENCES tax_configurations(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(140) NOT NULL,
    description TEXT,
    base_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    estimated_minutes INT NOT NULL DEFAULT 30,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_wash_service_org_code UNIQUE (organization_id, code)
);

CREATE TABLE wash_bookings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    customer_id UUID REFERENCES customers(id),
    vehicle_id UUID REFERENCES vehicles(id),
    wash_service_id UUID NOT NULL REFERENCES wash_services(id),
    token_number VARCHAR(30) NOT NULL,
    booking_type VARCHAR(20) NOT NULL DEFAULT 'WALK_IN',
    customer_name_snapshot VARCHAR(160),
    customer_mobile_snapshot VARCHAR(20),
    vehicle_reg_snapshot VARCHAR(40) NOT NULL,
    vehicle_type_snapshot VARCHAR(60),
    assigned_washer_id UUID REFERENCES users(id),
    status VARCHAR(30) NOT NULL DEFAULT 'RECEIVED',
    price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    tax_rate NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    total_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    notes TEXT,
    invoice_id UUID,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_wash_bookings_org_branch_status ON wash_bookings(organization_id, branch_id, status);

CREATE TABLE suppliers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(160) NOT NULL,
    contact_person VARCHAR(140),
    phone VARCHAR(30),
    email VARCHAR(160),
    gstin VARCHAR(20),
    address TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE spare_parts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    part_code VARCHAR(60) NOT NULL,
    barcode VARCHAR(80),
    name VARCHAR(160) NOT NULL,
    manufacturer VARCHAR(100),
    brand VARCHAR(100),
    compatible_models TEXT,
    tax_config_id UUID REFERENCES tax_configurations(id),
    purchase_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    selling_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    unit_of_measure VARCHAR(20) NOT NULL DEFAULT 'PCS',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_spare_part_org_code UNIQUE (organization_id, part_code)
);

CREATE TABLE inventory (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    spare_part_id UUID NOT NULL REFERENCES spare_parts(id),
    current_stock NUMERIC(12,3) NOT NULL DEFAULT 0.000,
    min_stock NUMERIC(12,3) NOT NULL DEFAULT 2.000,
    bin_location VARCHAR(60),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_inventory_branch_part UNIQUE (branch_id, spare_part_id),
    CONSTRAINT chk_inventory_non_negative CHECK (current_stock >= 0)
);
CREATE INDEX idx_inventory_org_branch ON inventory(organization_id, branch_id);

CREATE TABLE inventory_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    spare_part_id UUID NOT NULL REFERENCES spare_parts(id),
    transaction_type VARCHAR(30) NOT NULL,
    quantity_delta NUMERIC(12,3) NOT NULL,
    balance_after NUMERIC(12,3) NOT NULL,
    unit_cost NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    reference_type VARCHAR(40),
    reference_id UUID,
    supplier_id UUID REFERENCES suppliers(id),
    notes TEXT,
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_inv_tx_org_branch_date ON inventory_transactions(organization_id, branch_id, created_at DESC);

CREATE TABLE job_card_parts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID NOT NULL REFERENCES job_cards(id) ON DELETE CASCADE,
    spare_part_id UUID NOT NULL REFERENCES spare_parts(id),
    part_name_snapshot VARCHAR(160) NOT NULL,
    quantity NUMERIC(12,3) NOT NULL,
    unit_price NUMERIC(14,2) NOT NULL,
    tax_rate NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    total_amount NUMERIC(14,2) NOT NULL,
    issued_by UUID REFERENCES users(id),
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE estimates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    job_card_id UUID REFERENCES job_cards(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    estimate_number VARCHAR(40) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    subtotal NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    tax_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    grand_total NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    valid_until DATE,
    notes TEXT,
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_estimate_org_number UNIQUE (organization_id, estimate_number)
);

CREATE TABLE estimate_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    estimate_id UUID NOT NULL REFERENCES estimates(id) ON DELETE CASCADE,
    item_type VARCHAR(20) NOT NULL,
    reference_id UUID,
    description VARCHAR(220) NOT NULL,
    quantity NUMERIC(12,3) NOT NULL DEFAULT 1.000,
    unit_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    tax_rate NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    tax_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    line_total NUMERIC(14,2) NOT NULL DEFAULT 0.00
);

CREATE TABLE invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    customer_id UUID REFERENCES customers(id),
    vehicle_id UUID REFERENCES vehicles(id),
    job_card_id UUID REFERENCES job_cards(id),
    wash_booking_id UUID REFERENCES wash_bookings(id),
    estimate_id UUID REFERENCES estimates(id),
    invoice_number VARCHAR(40) NOT NULL,
    invoice_type VARCHAR(30) NOT NULL DEFAULT 'GST_TAX_INVOICE',
    supply_type VARCHAR(20) NOT NULL DEFAULT 'INTRA_STATE',
    financial_year VARCHAR(16) NOT NULL,
    place_of_supply_state VARCHAR(80),
    invoice_date DATE NOT NULL DEFAULT CURRENT_DATE,
    due_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'ISSUED',
    subtotal NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    taxable_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    cgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    sgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    igst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    grand_total NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    paid_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    balance_due NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    payment_terms VARCHAR(120),
    notes TEXT,
    cancelled_reason TEXT,
    cancelled_by UUID REFERENCES users(id),
    cancelled_at TIMESTAMPTZ,
    issued_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_invoice_org_number UNIQUE (organization_id, invoice_number)
);
CREATE INDEX idx_invoices_org_branch_date ON invoices(organization_id, branch_id, invoice_date DESC);
CREATE INDEX idx_invoices_status ON invoices(organization_id, status);

CREATE TABLE invoice_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    item_type VARCHAR(20) NOT NULL,
    reference_id UUID,
    hsn_sac_code VARCHAR(20),
    description VARCHAR(220) NOT NULL,
    quantity NUMERIC(12,3) NOT NULL DEFAULT 1.000,
    unit_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    taxable_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    tax_rate NUMERIC(5,2) NOT NULL DEFAULT 18.00,
    cgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    sgst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    igst_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    line_total NUMERIC(14,2) NOT NULL DEFAULT 0.00
);

CREATE TABLE credit_notes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    credit_note_number VARCHAR(40) NOT NULL,
    reason TEXT NOT NULL,
    amount NUMERIC(14,2) NOT NULL,
    tax_amount NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(14,2) NOT NULL,
    issued_by UUID REFERENCES users(id),
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_credit_note_org_num UNIQUE (organization_id, credit_note_number)
);

CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    customer_id UUID REFERENCES customers(id),
    payment_number VARCHAR(40) NOT NULL,
    idempotency_key VARCHAR(120),
    payment_type VARCHAR(20) NOT NULL DEFAULT 'PAYMENT',
    payment_method VARCHAR(30) NOT NULL,
    amount NUMERIC(14,2) NOT NULL,
    reference_number VARCHAR(100),
    payment_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    notes TEXT,
    recorded_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payment_org_number UNIQUE (organization_id, payment_number)
);
CREATE UNIQUE INDEX uq_payment_idempotency ON payments(organization_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX idx_payments_org_date ON payments(organization_id, branch_id, payment_date DESC);

CREATE TABLE expenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    category VARCHAR(60) NOT NULL,
    amount NUMERIC(14,2) NOT NULL,
    expense_date DATE NOT NULL DEFAULT CURRENT_DATE,
    payment_mode VARCHAR(30) NOT NULL,
    vendor VARCHAR(160),
    notes TEXT,
    receipt_attachment_id UUID REFERENCES document_attachments(id),
    approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    recorded_by UUID REFERENCES users(id),
    approved_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_expenses_org_branch_date ON expenses(organization_id, branch_id, expense_date DESC);

CREATE TABLE appointments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    service_id UUID REFERENCES services(id),
    scheduled_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    notes TEXT,
    next_service_due_date DATE,
    next_service_due_odometer INT,
    created_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_appointments_org_branch_sched ON appointments(organization_id, branch_id, scheduled_at);
