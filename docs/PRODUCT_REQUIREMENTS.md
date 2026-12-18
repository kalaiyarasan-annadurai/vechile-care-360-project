# VehicleCare 360 — Product Requirements Document (PRD)

## 1. Product Vision
**VehicleCare 360** is a production-oriented, SaaS-ready vehicle service centre management and billing platform supporting two-wheelers, three-wheelers, and four-wheelers. It unifies customer and vehicle management, searchable longitudinal service history, intake inspection, diagnosis & repair tracking, independent water-wash operations, spare parts inventory, GST-compliant Indian billing, payments, expenses, appointments, and analytics.

## 2. Target Users & Roles
1. **OWNER**: Full organization control across branches, users/roles, service catalog, GST/billing settings, reports, expenses, and audit logs.
2. **MANAGER**: Branch operations, staff oversight within permitted scope, job card assignment, operational approvals, inventory management, and branch reports.
3. **RECEPTIONIST**: Customer & vehicle registration, history lookup, appointments, job card creation, intake photos/complaints, estimates, and job status tracking.
4. **MECHANIC**: Assigned jobs, vehicle inspection findings, diagnosis (`SUSPECTED`/`CONFIRMED`/`UNRESOLVED`), repair logs, part requests, work completion submission (restricted from sensitive financial/business totals).
5. **CASHIER**: Approved estimates, GST/non-GST invoice issuance, payment collection (full/partial/advance/refunds), receipts, and outstanding balance management.
6. **WASHER**: Assigned water wash queue, wash execution status updates, completion notes.

## 3. Core Functional Scope
### 3.1 Multi-Tenant & Multi-Branch Foundation
- Hierarchy: `Organization -> Branch -> Employees & Operations`.
- Initial deployment: 1 Organization, 1 primary Branch, expandable to multiple organizations and branches without schema changes.
- Strict server-side tenant (`organization_id`) and branch (`branch_id`) isolation.

### 3.2 Customer & Vehicle Management
- One customer -> multiple vehicles.
- Duplicate mobile detection on registration; normalized registration number search (preserving original display formatting).
- Privacy-conscious design: consent tracking (`customer_consents`), masked/restricted display of sensitive identifiers (VIN/engine number) to unauthorized roles.
- **Primary Differentiator**: Instant searchable vehicle service history via registration number or customer mobile number showing past visits, complaints, diagnoses, repairs, replaced parts, odometer progression, wash visits, and invoices.

### 3.3 Job Card, Diagnosis & Repair Workflow
- Full status lifecycle: `DRAFT` -> `VEHICLE_RECEIVED` -> `INSPECTION_PENDING` -> `DIAGNOSIS_IN_PROGRESS` -> `ESTIMATE_PENDING` -> `WAITING_FOR_CUSTOMER_APPROVAL` -> `APPROVED` -> `REPAIR_IN_PROGRESS` -> `WAITING_FOR_PARTS` -> `QUALITY_CHECK` -> `READY_FOR_DELIVERY` -> `DELIVERED` (plus `CANCELLED`).
- Strict server-side state transition validation and immutable `job_status_history`.
- Clear separation of Customer Complaints, Mechanic Inspections, Diagnoses (append-only/versioned with confidence status), and Repairs Performed.
- Intake & repair photo attachments via S3-compatible storage abstraction.

### 3.4 Independent Water Wash Management
- Dedicated wash catalog (Bike/Car Basic, Foam, Premium, Interior, Exterior, Detailing, configurable).
- Walk-in and booked wash intake with sequential wash token generation without requiring a full mechanical job card.
- Live washer queue (`BOOKED`/`RECEIVED` -> `IN_PROGRESS` -> `QUALITY_CHECK` -> `COMPLETED` -> `DELIVERED`).
- Linked to customer & vehicle service history and billing whenever customer/vehicle details are present.

### 3.5 Configurable Catalog, Inventory & Billing
- Configurable vehicle categories, brands, models, service categories, services, branch pricing overrides, and GST tax slabs (`0%`, `5%`, `12%`, `18%`, `28%`, configurable).
- Spare parts inventory with append-only `inventory_transactions` ledger (purchase, receipt, adjustment, issue on job card, return, inter-branch transfer), low-stock alerts, and valuation.
- Estimates vs. issued GST/non-GST invoices; intra-state (CGST+SGST) vs. inter-state (IGST) calculation using exact `BigDecimal` arithmetic.
- Immutable issued invoices; corrections via Credit Notes or auditable Cancellation.
- Multi-payment support (Cash, UPI, Bank Transfer, Card, configurable) with idempotency protection, partial payments, and PDF generation (Job Card, Estimate, Invoice, Payment Receipt, Inspection/History summary).

### 3.6 Expenses, Appointments, Analytics & Localization
- Operating expense tracking with categories, payment modes, vendor, and approval status; clear separation of recognized revenue vs. collected cash vs. operating expenses.
- Appointment scheduling with rescheduling/cancellation and service interval reminders.
- Real-data dashboard and reports with date-range and branch filters.
- Full **English (default)** and **Tamil** localization across UI, validation messages, status badges, and printable documents, persisted per user.
- Responsive desktop + touch-friendly mobile UX + PWA support.
