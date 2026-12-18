# VehicleCare 360 — Database Design

## 1. Conventions
- **Engine**: PostgreSQL (tested on 16/18).
- **Primary Keys**: `UUID` generated via `gen_random_uuid()` / application UUIDv4.
- **Timestamps**: `TIMESTAMPTZ` stored in UTC (`created_at`, `updated_at`).
- **Monetary & Quantity Types**:
  - Currency amounts: `NUMERIC(14, 2)`
  - Tax percentages / discounts: `NUMERIC(5, 2)`
  - Quantities: `NUMERIC(12, 3)`
- **Tenant & Branch Columns**: Every business table carries `organization_id UUID NOT NULL REFERENCES organizations(id)`; branch-scoped tables carry `branch_id UUID NOT NULL REFERENCES branches(id)`.
- **Soft Delete / Immutability**: Financial documents (`invoices`, `credit_notes`, `payments`), `inventory_transactions`, `job_status_history`, `diagnoses`, and `audit_logs` are never physically deleted or silently overwritten.

## 2. Core Entities & Tables

### 2.1 Tenancy & Identity
- `organizations`: `id`, `name`, `legal_name`, `gstin`, `state_code`, `state_name`, `phone`, `email`, `address`, `timezone`, `currency_code`, `invoice_prefix`, `financial_year_start_month`, `active`, `created_at`, `updated_at`
- `branches`: `id`, `organization_id`, `code`, `name`, `phone`, `email`, `address`, `city`, `state`, `state_code`, `postal_code`, `gstin`, `is_primary`, `active`, `created_at`, `updated_at`
- `roles`: `id`, `code` (`OWNER`, `MANAGER`, `RECEPTIONIST`, `MECHANIC`, `CASHIER`, `WASHER`), `name`, `description`
- `permissions`: `id`, `code`, `module`, `description`
- `role_permissions`: `role_id`, `permission_id`
- `users`: `id`, `organization_id`, `primary_branch_id`, `full_name`, `email`, `mobile`, `password_hash`, `preferred_language` (`en`/`ta`), `active`, `last_login_at`, `created_at`, `updated_at`
- `user_roles`: `user_id`, `role_id`
- `user_branches`: `user_id`, `branch_id`
- `refresh_tokens`: `id`, `user_id`, `token_hash`, `expires_at`, `revoked`, `created_at`

### 2.2 Customers & Vehicles
- `customers`: `id`, `organization_id`, `primary_branch_id`, `full_name`, `primary_mobile`, `alt_mobile`, `email`, `address`, `city`, `state`, `state_code`, `postal_code`, `notes`, `preferred_language`, `status` (`ACTIVE`/`INACTIVE`), `created_at`, `updated_at`
  - Unique index: `(organization_id, primary_mobile)`
- `customer_consents`: `id`, `organization_id`, `customer_id`, `consent_type` (`SERVICE_UPDATES`, `PROMOTIONAL`, `WHATSAPP`), `granted`, `granted_at`, `revoked_at`, `source`, `created_at`
- `vehicle_categories`: `id`, `organization_id`, `code`, `name`, `active`
- `vehicle_brands`: `id`, `organization_id`, `name`, `active`
- `vehicle_models`: `id`, `organization_id`, `brand_id`, `category_id`, `name`, `fuel_type`, `active`
- `vehicles`: `id`, `organization_id`, `customer_id`, `category_id`, `brand_id`, `model_id`, `registration_number`, `registration_number_normalized`, `variant`, `manufacturing_year`, `fuel_type`, `colour`, `vin_number`, `engine_number`, `current_odometer`, `notes`, `created_at`, `updated_at`
  - Unique index: `(organization_id, registration_number_normalized)`

### 2.3 Service Catalog & Tax Config
- `tax_configurations`: `id`, `organization_id`, `name`, `code`, `total_rate`, `cgst_rate`, `sgst_rate`, `igst_rate`, `sac_hsn_code`, `active`
- `service_categories`: `id`, `organization_id`, `name`, `code`, `description`, `active`
- `services`: `id`, `organization_id`, `category_id`, `vehicle_category_id`, `brand_id`, `model_id`, `tax_config_id`, `service_code`, `name`, `description`, `labour_price`, `estimated_duration_minutes`, `active`, `created_at`, `updated_at`
- `branch_service_prices`: `id`, `organization_id`, `branch_id`, `service_id`, `labour_price`, `active`

### 2.4 Job Cards, Inspections, Diagnoses & Repairs
- `job_cards`: `id`, `organization_id`, `branch_id`, `customer_id`, `vehicle_id`, `job_card_number`, `arrival_at`, `odometer_reading`, `fuel_level`, `vehicle_condition`, `existing_damage`, `initial_inspection_notes`, `assigned_mechanic_id`, `estimated_delivery_at`, `estimate_amount`, `approval_status` (`PENDING`, `APPROVED`, `REJECTED`), `approved_at`, `approved_by_name`, `status`, `delivered_at`, `created_by`, `created_at`, `updated_at`
  - Unique index: `(organization_id, job_card_number)`
- `job_card_complaints`: `id`, `organization_id`, `job_card_id`, `complaint_text`, `severity`, `recorded_by`, `created_at`
- `inspections`: `id`, `organization_id`, `branch_id`, `job_card_id`, `inspector_id`, `findings`, `checklist_json`, `inspected_at`, `created_at`
- `diagnoses`: `id`, `organization_id`, `branch_id`, `job_card_id`, `version_number`, `parent_diagnosis_id`, `title`, `details`, `confidence_status` (`SUSPECTED`, `CONFIRMED`, `UNRESOLVED`), `diagnosed_by`, `diagnosed_at`, `created_at`
- `repair_records`: `id`, `organization_id`, `branch_id`, `job_card_id`, `diagnosis_id`, `mechanic_id`, `description`, `additional_findings`, `quality_check_notes`, `warranty_info`, `started_at`, `completed_at`, `created_at`
- `job_card_parts`: `id`, `organization_id`, `branch_id`, `job_card_id`, `spare_part_id`, `part_name_snapshot`, `quantity`, `unit_price`, `tax_rate`, `total_amount`, `issued_by`, `issued_at`
- `job_card_labour`: `id`, `organization_id`, `branch_id`, `job_card_id`, `service_id`, `description`, `mechanic_id`, `hours`, `unit_price`, `tax_rate`, `total_amount`, `created_at`
- `job_status_history`: `id`, `organization_id`, `branch_id`, `job_card_id`, `from_status`, `to_status`, `changed_by`, `remarks`, `changed_at`

### 2.5 Water Wash Management
- `wash_services`: `id`, `organization_id`, `vehicle_category_id`, `tax_config_id`, `code`, `name`, `description`, `base_price`, `estimated_minutes`, `active`, `created_at`, `updated_at`
- `wash_bookings`: `id`, `organization_id`, `branch_id`, `customer_id`, `vehicle_id`, `wash_service_id`, `token_number`, `booking_type` (`WALK_IN`, `BOOKED`), `vehicle_reg_snapshot`, `vehicle_type_snapshot`, `assigned_washer_id`, `status` (`RECEIVED`, `IN_PROGRESS`, `QUALITY_CHECK`, `COMPLETED`, `DELIVERED`, `CANCELLED`), `price`, `tax_rate`, `total_amount`, `notes`, `invoice_id`, `received_at`, `completed_at`, `delivered_at`, `created_at`, `updated_at`

### 2.6 Inventory & Spare Parts
- `suppliers`: `id`, `organization_id`, `name`, `contact_person`, `phone`, `email`, `gstin`, `address`, `active`, `created_at`
- `spare_parts`: `id`, `organization_id`, `part_code`, `barcode`, `name`, `manufacturer`, `brand`, `compatible_models`, `tax_config_id`, `purchase_price`, `selling_price`, `unit_of_measure`, `active`, `created_at`, `updated_at`
  - Unique index: `(organization_id, part_code)`
- `inventory`: `id`, `organization_id`, `branch_id`, `spare_part_id`, `current_stock`, `min_stock`, `bin_location`, `updated_at`
  - Unique index: `(branch_id, spare_part_id)`
- `inventory_transactions`: `id`, `organization_id`, `branch_id`, `spare_part_id`, `transaction_type` (`PURCHASE`, `RECEIPT`, `ADJUSTMENT`, `ISSUE`, `RETURN`, `TRANSFER_OUT`, `TRANSFER_IN`), `quantity_delta`, `balance_after`, `unit_cost`, `reference_type`, `reference_id`, `supplier_id`, `notes`, `created_by`, `created_at`

### 2.7 Billing, Payments & Expenses
- `estimates`: `id`, `organization_id`, `branch_id`, `job_card_id`, `customer_id`, `vehicle_id`, `estimate_number`, `status` (`DRAFT`, `SENT`, `APPROVED`, `REJECTED`, `CONVERTED`), `subtotal`, `discount_amount`, `tax_amount`, `grand_total`, `valid_until`, `notes`, `created_by`, `created_at`, `updated_at`
- `estimate_items`: `id`, `estimate_id`, `item_type` (`SERVICE`, `PART`, `LABOUR`), `reference_id`, `description`, `quantity`, `unit_price`, `discount_amount`, `tax_rate`, `tax_amount`, `line_total`
- `invoices`: `id`, `organization_id`, `branch_id`, `customer_id`, `vehicle_id`, `job_card_id`, `wash_booking_id`, `estimate_id`, `invoice_number`, `invoice_type` (`GST_TAX_INVOICE`, `NON_GST_BILL`, `PRO_FORMA`), `supply_type` (`INTRA_STATE`, `INTER_STATE`), `financial_year`, `place_of_supply_state`, `invoice_date`, `due_date`, `status` (`ISSUED`, `PARTIALLY_PAID`, `PAID`, `CANCELLED`), `subtotal`, `discount_amount`, `taxable_amount`, `cgst_amount`, `sgst_amount`, `igst_amount`, `grand_total`, `paid_amount`, `balance_due`, `payment_terms`, `notes`, `cancelled_reason`, `cancelled_by`, `cancelled_at`, `issued_by`, `created_at`, `updated_at`
  - Unique index: `(organization_id, invoice_number)`
- `invoice_items`: `id`, `invoice_id`, `item_type`, `reference_id`, `hsn_sac_code`, `description`, `quantity`, `unit_price`, `discount_amount`, `taxable_amount`, `tax_rate`, `cgst_amount`, `sgst_amount`, `igst_amount`, `line_total`
- `credit_notes`: `id`, `organization_id`, `branch_id`, `invoice_id`, `credit_note_number`, `reason`, `amount`, `tax_amount`, `total_amount`, `issued_by`, `issued_at`
- `payments`: `id`, `organization_id`, `branch_id`, `invoice_id`, `customer_id`, `payment_number`, `idempotency_key`, `payment_type` (`PAYMENT`, `ADVANCE`, `REFUND`), `payment_method` (`CASH`, `UPI`, `BANK_TRANSFER`, `CARD`, `OTHER`), `amount`, `reference_number`, `payment_date`, `notes`, `recorded_by`, `created_at`
  - Unique index: `(organization_id, idempotency_key)` where `idempotency_key IS NOT NULL`
- `expenses`: `id`, `organization_id`, `branch_id`, `category`, `amount`, `expense_date`, `payment_mode`, `vendor`, `notes`, `receipt_attachment_id`, `approval_status` (`PENDING`, `APPROVED`, `REJECTED`), `recorded_by`, `approved_by`, `created_at`, `updated_at`

### 2.8 Appointments, Notifications, Documents & Audit
- `appointments`: `id`, `organization_id`, `branch_id`, `customer_id`, `vehicle_id`, `service_id`, `scheduled_at`, `status` (`SCHEDULED`, `CONFIRMED`, `ARRIVED`, `RESCHEDULED`, `CANCELLED`, `COMPLETED`), `notes`, `next_service_due_date`, `next_service_due_odometer`, `created_by`, `created_at`, `updated_at`
- `notifications`: `id`, `organization_id`, `branch_id`, `recipient_user_id`, `customer_id`, `channel` (`IN_APP`, `WHATSAPP`, `EMAIL`), `title`, `message`, `status` (`UNREAD`, `READ`, `QUEUED`, `NOT_CONFIGURED`), `created_at`
- `document_attachments`: `id`, `organization_id`, `branch_id`, `entity_type` (`JOB_CARD`, `DIAGNOSIS`, `REPAIR`, `VEHICLE`, `EXPENSE`), `entity_id`, `file_name`, `content_type`, `file_size`, `storage_key`, `uploaded_by`, `created_at`
- `audit_logs`: `id`, `organization_id`, `branch_id`, `actor_user_id`, `actor_email`, `action`, `entity_type`, `entity_id`, `summary`, `details_json`, `ip_address`, `created_at`
