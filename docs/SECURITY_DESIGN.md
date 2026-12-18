# VehicleCare 360 — Security Design

## 1. Authentication & Session Security
- **Password Hashing**: BCrypt (`BCryptPasswordEncoder` strength 12).
- **JWT Access Tokens**: Signed with HMAC-SHA256 using environment-injected `JWT_SECRET` (minimum 256-bit). Short TTL (15–30 minutes).
- **Refresh Tokens**: Cryptographically random opaque tokens stored hashed (SHA-256) in `refresh_tokens` with rotation on use and explicit revocation on logout.
- **Auth Rate Limiting**: Sliding-window per-IP/username rate limiter on `POST /api/v1/auth/login` (e.g., max 10 attempts per minute) returning `429 Too Many Requests`.

## 2. Authorization & RBAC Permission Matrix
Every endpoint enforces `@PreAuthorize("hasAuthority('...')")` or fine-grained permission checks:
- **OWNER**: All permissions (`ORG_MANAGE`, `BRANCH_MANAGE`, `EMPLOYEE_MANAGE`, `CATALOG_MANAGE`, `CUSTOMER_READ/WRITE`, `VEHICLE_READ/WRITE`, `VEHICLE_SENSITIVE_VIEW`, `JOBCARD_CREATE/READ/UPDATE`, `DIAGNOSIS_WRITE`, `REPAIR_WRITE`, `WASH_MANAGE`, `INVENTORY_READ/WRITE`, `ESTIMATE_MANAGE`, `INVOICE_ISSUE/CANCEL`, `PAYMENT_RECORD`, `EXPENSE_MANAGE`, `REPORT_VIEW_FINANCIAL`, `REPORT_VIEW_OPS`, `AUDIT_VIEW`).
- **MANAGER**: Branch operations, employee assignment within branch, job assignment, approvals, inventory, operational & branch financial reports.
- **RECEPTIONIST**: Customer/vehicle CRUD, history read, appointments, job card creation, complaints, photos, estimates, status view, wash booking intake.
- **MECHANIC**: Assigned job card read, inspection, diagnosis, repair notes, part issue request, status update to `QUALITY_CHECK`; **no access** to `REPORT_VIEW_FINANCIAL`, `INVOICE_ISSUE/CANCEL`, `PAYMENT_RECORD`, `EXPENSE_MANAGE`, or full customer billing/VIN unless explicitly permitted.
- **CASHIER**: Approved estimates, invoice generation, payment recording, receipts, outstanding report; no diagnosis/repair/employee/inventory-admin mutations.
- **WASHER**: Assigned wash jobs read, wash status & notes update; no access to financial, billing, customer PII beyond vehicle/first-name needed for service.

## 3. Tenant & Branch Isolation
- `organization_id` is ALWAYS derived from the authenticated `UserPrincipal`, never from client payloads.
- `X-Branch-Id` is checked against the user's `user_branches` assignment (or org membership for `OWNER`). Invalid branch headers return `403 Forbidden`.
- Cross-organization entity lookups return `403 Forbidden` or `404 Not Found` and are verified by dedicated tenant-isolation integration tests.

## 4. Data Privacy, File Upload & Auditability
- **VIN/Engine Masking**: Full VIN and engine numbers are masked (`******1234`) unless user has `VEHICLE_SENSITIVE_VIEW` (`OWNER`, `MANAGER`, `RECEPTIONIST`).
- **Consent**: `customer_consents` records explicit opt-in for promotional/WhatsApp communications.
- **Uploads**: Strict MIME-type allowlist (`image/jpeg`, `image/png`, `image/webp`, `application/pdf`), max file size limit (10 MB), randomized UUID storage keys, authenticated download endpoint verifying `organization_id`.
- **Audit Logs**: All mutations to customers, vehicles, job card status, diagnoses, invoices (issue/cancel/credit note), payments, inventory adjustments, employee roles, and branches write immutable records to `audit_logs`.
- **Secrets**: Zero secrets committed; `.env.example` documents required variables (`DB_PASSWORD`, `JWT_SECRET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`).
