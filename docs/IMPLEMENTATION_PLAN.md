# VehicleCare 360 — Implementation Plan

## Execution Phases
- **Phase 0 — Inspect & Plan**: Inspect environment, author architecture, database, API, security, and test documentation, initialize `DEVELOPMENT_STATUS.md`.
- **Phase 1 — Project Foundation**: Maven Spring Boot 3.4 + Java 21 backend, Flyway migrations, PostgreSQL connection, React TS + Vite + MUI frontend, JWT auth + refresh tokens, Tenant/Branch filter, RBAC permission matrix, Docker Compose, health checks.
- **Phase 2 — Customer & Vehicle Management**: Customer CRUD, duplicate check, consents, vehicle catalog (categories/brands/models), vehicle registration, normalized search, VIN/engine masking.
- **Phase 3 — Job Card & Service History**: Job card creation, complaint intake, mechanic inspection, versioned diagnosis, repair log, status state machine, timeline, photo attachments, searchable longitudinal vehicle history.
- **Phase 4 — Water Wash**: Wash service catalog, walk-in/booked wash intake, sequential token number, washer assignment, live queue, mobile-friendly washer view, wash billing.
- **Phase 5 — Billing & Payments**: Tax slabs, estimates, intra/inter-state GST invoices, credit notes, invoice cancellation, `BigDecimal` math, multi-mode payments with idempotency, OpenPDF output for Job Card, Estimate, Invoice, Receipt.
- **Phase 6 — Inventory & Expenses**: Suppliers, spare parts, branch stock, append-only inventory ledger, job card part issue integration, low-stock alerts, inter-branch transfers, operating expenses.
- **Phase 7 — Dashboard & Reports**: Real-data KPIs, revenue vs collected vs expense breakdown, wash vs mechanical revenue, mechanic productivity, inventory movements, branch performance charts.
- **Phase 8 — Mobile UX & Localization**: Full `en` and `ta` translations, language preference persistence, responsive mobile card layouts, bottom navigation, camera upload support, PWA manifest/service worker.
- **Phase 9 — Multi-Branch Readiness & Verification**: Branch CRUD & selector, branch transfer & consolidated org report, full backend unit/integration/tenant-isolation/RBAC tests, frontend Vitest tests, Playwright E2E acceptance suite, backup/restore scripts & AWS deployment guide.

## Documented Assumptions
1. Local PostgreSQL 18 (or Docker PostgreSQL 16 in containerized setups) runs locally for dev/test because Docker Desktop is not installed in the host CLI environment; full Docker Compose & Dockerfiles are still provided and validated structurally.
2. External object storage defaults to local filesystem storage in dev/test (`storage.provider=local`) with an S3-compatible implementation (`S3StorageService`) ready via environment variables for production.
3. External WhatsApp/SMS providers are exposed via an explicit `NotificationGateway` abstraction (`whatsapp.enabled=false` by default) and user-initiated WhatsApp Web share links for PDFs/summaries, without faking automated delivery.
4. Initial seeded dev organization ("Apex Auto & Bike Care") and primary branch ("Chennai Main Branch") provide realistic master data (Bajaj, Honda, KTM, TVS, Hero, Yamaha, Royal Enfield, Maruti, Hyundai, Tata, Mahindra; GST slabs 0/5/12/18/28%; sample services and parts) under the `dev` profile only, plus a dedicated bootstrap/seed setup for initial Owner login.
