# VehicleCare 360 — System Architecture

## 1. Architectural Style: Modular Monolith
VehicleCare 360 is built as a **Spring Boot 3.x Modular Monolith** paired with a **React + TypeScript + Vite SPA/PWA**.
Microservices are intentionally avoided in Phase 1 to eliminate distributed transaction complexity while maintaining clean module boundaries inside `com.vehiclecare360`.

## 2. Backend Module Structure
Each module encapsulates its own domain entities, repositories, services, DTOs, and REST controllers, communicating through clean service interfaces or domain events without circular dependencies:

- `common`: Base tenant/audit entities, `TenantContext`, security filters, exception handling (`@RestControllerAdvice`), pagination DTOs, storage service abstraction (local/S3-compatible).
- `identity`: Users, roles, permissions, RBAC enforcement, JWT access & refresh token lifecycle, auth rate limiter, user language preference.
- `organization`: Organization profile, GSTIN, default timezone/currency, invoice sequence configuration.
- `branch`: Branch management, user-branch access mapping, branch validation.
- `customer`: Customer directory, mobile search, duplicate check, consents.
- `vehicle`: Vehicle categories, brands, models, vehicles, normalized registration search, aggregated vehicle history view.
- `servicecatalog`: Service categories, configurable services, tax slabs, branch price overrides.
- `jobcard`: Job cards, complaints, intake photos, status transition engine, job activity timeline.
- `diagnosis`: Inspections and append-only/versioned diagnosis records (`SUSPECTED`, `CONFIRMED`, `UNRESOLVED`).
- `repair`: Repair records, job card parts consumption, labour charges, quality-check sign-off.
- `washmanagement`: Wash service catalog, wash bookings/walk-ins, token generation, washer queue.
- `inventory`: Suppliers, spare parts, branch inventory balances, immutable `inventory_transactions` ledger, inter-branch transfers, low-stock queries.
- `billing`: Estimates, GST/non-GST invoices, tax engine (CGST/SGST vs IGST), credit notes, invoice cancellation, PDF generation (OpenPDF).
- `payment`: Payments, idempotency protection, partial/full/refund recording, invoice balance updates, receipt generation.
- `expense`: Expense recording, categories, approval workflow.
- `appointment`: Service appointments, status lifecycle, due reminders.
- `notification`: Notification records and pluggable provider interface (in-app persistence active; WhatsApp/Email external providers clearly abstracted via configuration).
- `reporting`: Real-time SQL/JPA aggregations for dashboard KPIs and operational/financial reports.
- `audit`: Immutable audit trail for all sensitive state mutations.

## 3. Multi-Tenant & Multi-Branch Isolation Flow
1. User authenticates via `POST /api/v1/auth/login` -> receives short-lived JWT access token + rotated refresh token containing `userId`, `organizationId`, `roles`, `permissions`.
2. Every authenticated API request passes through `JwtAuthenticationFilter` and `TenantContextFilter`.
3. `TenantContextFilter` extracts `organizationId` exclusively from the verified JWT/user record and resolves the active `branchId` from `X-Branch-Id` header (falling back to the user's primary branch if allowed, and rejecting with `403 Forbidden` if the user lacks access to that branch).
4. All repositories/services filter strictly by `TenantContext.getOrganizationId()` and validated `branchId` (or allowed branches for org-wide Owner views).
5. `TenantContext` is cleared in a `finally` block after request completion.

## 4. Frontend Architecture
- **React 18 + TypeScript + Vite**: Strict type checking, code splitting by route.
- **Material UI (MUI)**: Custom automotive-inspired theme (Slate/Cobalt primary, Amber/Emerald/Crimson semantic statuses), responsive AppShell (collapsible desktop sidebar, mobile bottom/drawer navigation, touch-friendly cards).
- **TanStack Query**: Server-state caching, optimistic invalidation, centralized error handling.
- **React Hook Form + Zod**: Schema-validated forms with localized (`i18next`) error messages.
- **Axios**: Centralized HTTP client with `Authorization: Bearer` injection, `X-Branch-Id` header injection, and automatic single-flight token refresh on `401`.
- **i18next**: `en` (default) and `ta` (Tamil) namespaces, synced with backend user profile preference.

## 5. Storage & Infrastructure
- **PostgreSQL 16/18** with Flyway schema migrations and UTC `TIMESTAMPTZ` columns.
- **Object Storage**: `StorageService` interface with `LocalFileStorageService` (dev) and `S3StorageService` (AWS S3 / MinIO compatible via AWS SDK / presigned or proxied access-controlled URLs).
- **Containerization**: Dockerfiles for backend and frontend + `docker-compose.yml` for local full-stack execution + AWS ECS/RDS/S3 deployment blueprint.
