# VehicleCare 360 — Development Status

| Phase | Description | Status | Notes |
|---|---|---|---|
| Phase 0 | Inspect & Plan | Completed | 7 architecture/design docs created in `docs/`. |
| Phase 1 | Project Foundation | Completed | Java 21 + Spring Boot 3.4.5, Flyway V1–V5, PostgreSQL 18.3, JWT + refresh tokens, TenantContext, RBAC. |
| Phase 2 | Customer & Vehicle Management | Completed | Customer CRUD, duplicate detection, consents, vehicle catalog, normalized reg search, VIN masking. |
| Phase 3 | Job Card & Service History | Completed | 13-state workflow, complaints, inspections, append-only versioned diagnoses, repairs, PDF, attachments, longitudinal vehicle history. |
| Phase 4 | Water Wash | Completed | Configurable wash packages, walk-in/booked intake, sequential tokens, washer queue, direct billing. |
| Phase 5 | Billing & Payments | Completed | Estimates, GST (CGST/SGST & IGST) & Non-GST invoices, credit notes, cancellation, idempotent payments, OpenPDF receipts. |
| Phase 6 | Inventory & Expenses | Completed | Suppliers, spare parts, append-only stock ledger, transactional job part deduction, low-stock alerts, inter-branch transfer, expenses. |
| Phase 7 | Dashboard & Reports | Completed | Real-data KPIs, revenue vs collected vs expense analytics, mechanic productivity, branch comparison, Recharts visualizations. |
| Phase 8 | Mobile UX & Localization | Completed | Full English & Tamil (`en`/`ta`) i18next support, responsive cards/bottom nav, mobile camera upload, PWA manifest & SW. |
| Phase 9 | Multi-Branch Readiness & Deployment | Completed | Branch CRUD & selector, consolidated org reports, Dockerfiles/Compose, backup/restore scripts, AWS & operations docs, plus live GCP Plan A (Cloud Run + Firebase Hosting + Neon Postgres). |
| Enhancement 1 | Flexible Job Card Creation & Linking | Completed | Flyway V6 (`is_incomplete`, nullable `customer_id`/`vehicle_id`, immutable intake snapshots, idempotency key); 3-mode intake (`EXISTING`, `QUICK_REGISTER`, `JOB_CARD_ONLY`); duplicate mobile detection; ownership mismatch guard + override; later customer/vehicle master registration & linking (`link-customer`/`link-vehicle`); responsive UI + EN/TA i18n. |
| Enhancement 2 | Mobile Staff Training & Guide (`/tutorial`) | Completed | Authenticated-only `/tutorial` page with 9 real `390x844` mobile screenshots in `frontend/public/guide/`, role tabs, keyword search, tap-to-zoom viewer, live screen shortcuts, print manual, local training checklist, and EN/TA i18n. |
| Enhancement 3 | AI Voice & Text Assistant (`/assistant`) | Completed | Read-only Spring Boot `assistant` module with Gemini 2.5 Flash tool-calling + deterministic fallback, strict `TenantContext` & RBAC enforcement across 10 read tools, 2-wheeler Q&A, hybrid Web Speech / audio upload mic (`ta-IN`/`en-IN`) + TTS playback, and interactive result cards. |
| Enhancement 4 | Android Capacitor Wrapper (`frontend/android/`) | Completed | `@capacitor/core`, `@capacitor/cli`, `@capacitor/android` configured (`com.vehiclecare360.app`, `.env.android`, `AndroidManifest.xml` camera/mic permissions, backend CORS updated); Android SDK tools installed & `app-debug.apk` built cleanly via Gradle. |
