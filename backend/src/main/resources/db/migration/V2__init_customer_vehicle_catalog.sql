-- V2: Customers, Consents, Vehicles, Vehicle Catalog, Tax & Service Catalog

CREATE TABLE customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    primary_branch_id UUID REFERENCES branches(id),
    full_name VARCHAR(160) NOT NULL,
    primary_mobile VARCHAR(20) NOT NULL,
    alt_mobile VARCHAR(20),
    email VARCHAR(160),
    address TEXT,
    city VARCHAR(80),
    state VARCHAR(80),
    state_code VARCHAR(10),
    postal_code VARCHAR(20),
    notes TEXT,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'en',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_customer_org_mobile UNIQUE (organization_id, primary_mobile)
);
CREATE INDEX idx_customers_org_mobile ON customers(organization_id, primary_mobile);
CREATE INDEX idx_customers_org_name ON customers(organization_id, full_name);

CREATE TABLE customer_consents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    customer_id UUID NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    consent_type VARCHAR(40) NOT NULL,
    granted BOOLEAN NOT NULL DEFAULT FALSE,
    granted_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    source VARCHAR(60),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_customer_consent UNIQUE (customer_id, consent_type)
);

CREATE TABLE vehicle_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_vcat_org_code UNIQUE (organization_id, code)
);

CREATE TABLE vehicle_brands (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_vbrand_org_name UNIQUE (organization_id, name)
);

CREATE TABLE vehicle_models (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    brand_id UUID NOT NULL REFERENCES vehicle_brands(id),
    category_id UUID NOT NULL REFERENCES vehicle_categories(id),
    name VARCHAR(120) NOT NULL,
    fuel_type VARCHAR(30),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_vmodel_org_brand_name UNIQUE (organization_id, brand_id, name)
);

CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
    category_id UUID NOT NULL REFERENCES vehicle_categories(id),
    brand_id UUID NOT NULL REFERENCES vehicle_brands(id),
    model_id UUID NOT NULL REFERENCES vehicle_models(id),
    registration_number VARCHAR(40) NOT NULL,
    registration_number_normalized VARCHAR(40) NOT NULL,
    variant VARCHAR(80),
    manufacturing_year INT,
    fuel_type VARCHAR(30),
    colour VARCHAR(40),
    vin_number VARCHAR(60),
    engine_number VARCHAR(60),
    current_odometer INT NOT NULL DEFAULT 0,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_vehicle_org_reg UNIQUE (organization_id, registration_number_normalized)
);
CREATE INDEX idx_vehicles_org_reg ON vehicles(organization_id, registration_number_normalized);
CREATE INDEX idx_vehicles_customer ON vehicles(organization_id, customer_id);

CREATE TABLE tax_configurations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(100) NOT NULL,
    code VARCHAR(40) NOT NULL,
    total_rate NUMERIC(5,2) NOT NULL,
    cgst_rate NUMERIC(5,2) NOT NULL,
    sgst_rate NUMERIC(5,2) NOT NULL,
    igst_rate NUMERIC(5,2) NOT NULL,
    sac_hsn_code VARCHAR(20),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_tax_org_code UNIQUE (organization_id, code)
);

CREATE TABLE service_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    code VARCHAR(40) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_scat_org_code UNIQUE (organization_id, code)
);

CREATE TABLE services (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    category_id UUID NOT NULL REFERENCES service_categories(id),
    vehicle_category_id UUID REFERENCES vehicle_categories(id),
    brand_id UUID REFERENCES vehicle_brands(id),
    model_id UUID REFERENCES vehicle_models(id),
    tax_config_id UUID REFERENCES tax_configurations(id),
    service_code VARCHAR(40) NOT NULL,
    name VARCHAR(160) NOT NULL,
    description TEXT,
    labour_price NUMERIC(14,2) NOT NULL DEFAULT 0.00,
    estimated_duration_minutes INT NOT NULL DEFAULT 60,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_service_org_code UNIQUE (organization_id, service_code)
);

CREATE TABLE branch_service_prices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    branch_id UUID NOT NULL REFERENCES branches(id),
    service_id UUID NOT NULL REFERENCES services(id) ON DELETE CASCADE,
    labour_price NUMERIC(14,2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_branch_service_price UNIQUE (branch_id, service_id)
);
