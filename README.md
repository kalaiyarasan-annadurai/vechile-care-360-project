# VehicleCare 360

**VehicleCare 360** is a production-oriented, SaaS-ready Vehicle Service Centre Management and GST Billing platform built with **Java 21 + Spring Boot 3.4 + PostgreSQL + Flyway** and **React + TypeScript + Vite + Material UI**.

## Key Capabilities
- **Multi-Tenant & Multi-Branch Ready**: Organization → Branch → Employees isolation enforced server-side via JWT + `TenantContext`.
- **RBAC Security**: 6 roles (`OWNER`, `MANAGER`, `RECEPTIONIST`, `MECHANIC`, `CASHIER`, `WASHER`) with granular backend `@PreAuthorize` checks and frontend navigation guards.
- **Customer & Multi-Vehicle Registry**: Duplicate-mobile detection, privacy consents, normalized registration number search, VIN/engine masking for non-authorized roles.
- **Longitudinal Vehicle Service History**: Instant lookup by registration number or customer mobile showing past complaints, versioned diagnoses, repairs, replaced parts, odometer progression, wash visits, and invoices.
- **Job Cards, Inspections & Versioned Diagnosis**: Validated 13-state workflow, append-only diagnosis versions (`SUSPECTED`, `CONFIRMED`, `UNRESOLVED`), repair logs, quality checks, photo/document attachments, and PDF export.
- **Independent Water Wash Workflow**: Walk-in and booked wash intake, sequential token generation, washer queue, and direct billing.
- **Inventory & Spare Parts**: Append-only `inventory_transactions` ledger, transactional job card part issuance, low-stock alerts, valuation, and inter-branch transfers.
- **Indian GST Billing & Payments**: `BigDecimal` intra-state (CGST+SGST) & inter-state (IGST) invoices, non-GST bills, pro forma, estimates, credit notes, auditable cancellation, idempotent multi-mode payments, and OpenPDF receipts/invoices.
- **Expenses, Appointments & Real-Data Analytics**: Operating expenses, service reminders, and live Recharts dashboards.
- **Bilingual (English & Tamil) + Mobile Responsive PWA**: Instant language toggle persisted per user, touch-friendly mobile layouts, and mobile camera upload support.

## Quick Start (Local)
See [DEPLOYMENT_AND_OPERATIONS.md](docs/DEPLOYMENT_AND_OPERATIONS.md) for local, Docker Compose, production bootstrap, AWS deployment, and database backup/restore instructions.

### Development Seed Accounts (`SPRING_PROFILES_ACTIVE=dev`, password: `Demo@123`)
- `owner@vehiclecare360.local` (`OWNER`)
- `manager@vehiclecare360.local` (`MANAGER`)
- `reception@vehiclecare360.local` (`RECEPTIONIST`)
- `mechanic@vehiclecare360.local` (`MECHANIC`)
- `cashier@vehiclecare360.local` (`CASHIER`)
- `washer@vehiclecare360.local` (`WASHER`)
