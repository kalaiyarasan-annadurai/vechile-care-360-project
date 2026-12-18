# VehicleCare 360 — API Design (`/api/v1`)

## 1. Conventions
- Base Path: `/api/v1`
- Auth Header: `Authorization: Bearer <accessToken>`
- Branch Header: `X-Branch-Id: <branchUuid>` (validated server-side against user's permitted branches)
- Standard Envelope:
  - Success: `{ "success": true, "data": <T>, "timestamp": "..." }`
  - Paginated: `{ "success": true, "data": { "content": [...], "page": 0, "size": 20, "totalElements": 100, "totalPages": 5 }, "timestamp": "..." }`
  - Error: `{ "success": false, "error": { "code": "...", "message": "...", "fieldErrors": {...} }, "timestamp": "..." }`
- OpenAPI/Swagger UI served at `/swagger-ui.html` and `/v3/api-docs`.

## 2. Endpoints by Domain

### Auth (`/api/v1/auth`)
- `POST /login` — Authenticate email/mobile + password; rate-limited; returns access token, refresh token, user profile, roles, permissions, branches.
- `POST /refresh` — Rotate refresh token and issue new access token.
- `POST /logout` — Revoke refresh token.
- `GET /me` — Current user details & active permissions.
- `PATCH /me/language` — Update `preferredLanguage` (`en`/`ta`).

### Organization & Branches (`/api/v1/organizations`, `/api/v1/branches`, `/api/v1/employees`)
- `GET /organizations/current`, `PUT /organizations/current`
- `GET /branches`, `POST /branches`, `PUT /branches/{id}`
- `GET /employees`, `POST /employees`, `PUT /employees/{id}`, `PATCH /employees/{id}/roles`
- `GET /roles` — List roles and permissions matrix.

### Customers (`/api/v1/customers`)
- `GET /customers` — Search by mobile/name, paginated.
- `POST /customers` — Create customer (duplicate mobile check).
- `GET /customers/{id}` — Profile + vehicles + outstanding summary + consents.
- `PUT /customers/{id}` — Update customer & consents.

### Vehicles (`/api/v1/vehicles`)
- `GET /vehicles` — Search/list.
- `GET /vehicles/search?query=...` — Search by normalized registration number or customer mobile.
- `POST /vehicles` — Register vehicle under customer.
- `GET /vehicles/{id}` — Vehicle details (VIN/engine masked for unauthorized roles).
- `PUT /vehicles/{id}` — Update vehicle.
- `GET /vehicles/{id}/history` — Complete longitudinal service history (job cards, complaints, diagnoses, repairs, replaced parts, odometer timeline, wash visits, invoices).
- Master data: `/api/v1/vehicle-catalog/categories`, `/brands`, `/models`.

### Service Catalog & Tax (`/api/v1/services`, `/api/v1/taxes`)
- `GET /services`, `POST /services`, `PUT /services/{id}`, `PUT /services/{id}/branch-price`
- `GET /service-categories`, `POST /service-categories`
- `GET /taxes`, `POST /taxes`, `PUT /taxes/{id}`

### Job Cards, Diagnosis & Repairs (`/api/v1/job-cards`)
- `POST /job-cards` — Create job card + initial complaints.
- `GET /job-cards` — Filter by status, mechanic, date, search query.
- `GET /job-cards/{id}` — Full job card detail, timeline, complaints, inspections, diagnoses, repairs, parts, labour, attachments.
- `PATCH /job-cards/{id}/status` — Validated state transition with remarks.
- `PATCH /job-cards/{id}/assign-mechanic`
- `POST /job-cards/{id}/complaints`
- `POST /job-cards/{id}/inspections`
- `POST /job-cards/{id}/diagnoses` — Append versioned diagnosis (`SUSPECTED`/`CONFIRMED`/`UNRESOLVED`).
- `POST /job-cards/{id}/repairs` — Record completed repair, quality notes, warranty.
- `POST /job-cards/{id}/parts` — Issue spare part from branch inventory to job card transactionally.
- `POST /job-cards/{id}/labour` — Add service/labour charge.
- `POST /job-cards/{id}/approval` — Record customer approval/rejection.
- `POST /job-cards/{id}/attachments` & `GET /attachments/{id}/download`
- `GET /job-cards/{id}/pdf` — Download Job Card / Inspection PDF.

### Water Wash (`/api/v1/wash-services`, `/api/v1/wash-bookings`)
- `GET /wash-services`, `POST /wash-services`, `PUT /wash-services/{id}`
- `POST /wash-bookings` — Walk-in or booked wash intake with sequential token generation.
- `GET /wash-bookings` — Live queue & history filters.
- `PATCH /wash-bookings/{id}/assign` — Assign washer.
- `PATCH /wash-bookings/{id}/status` — Update wash workflow status.
- `POST /wash-bookings/{id}/invoice` — Generate invoice directly for wash booking.

### Estimates, Invoices & Payments (`/api/v1/estimates`, `/api/v1/invoices`, `/api/v1/payments`)
- `POST /estimates`, `GET /estimates`, `GET /estimates/{id}`, `PATCH /estimates/{id}/status`, `GET /estimates/{id}/pdf`
- `POST /invoices` — Generate GST/Non-GST invoice from job card, estimate, or wash booking.
- `GET /invoices`, `GET /invoices/{id}`, `GET /invoices/{id}/pdf`
- `POST /invoices/{id}/cancel` — Auditable cancellation.
- `POST /invoices/{id}/credit-notes` — Issue credit note.
- `POST /invoices/{id}/payments` — Record payment (with `Idempotency-Key` support) or refund.
- `GET /payments/{id}/receipt-pdf`

### Inventory & Expenses (`/api/v1/inventory`, `/api/v1/expenses`)
- `GET /suppliers`, `POST /suppliers`
- `GET /spare-parts`, `POST /spare-parts`, `PUT /spare-parts/{id}`
- `GET /inventory` — Branch stock list + valuation.
- `GET /inventory/low-stock`
- `GET /inventory/transactions` — Movement ledger.
- `POST /inventory/transactions` — Purchase, receipt, adjustment, return, or inter-branch transfer.
- `GET /expenses`, `POST /expenses`, `PATCH /expenses/{id}/approve`

### Appointments, Notifications, Reports & Audit
- `GET /appointments`, `POST /appointments`, `PATCH /appointments/{id}/status`, `GET /appointments/reminders`
- `GET /notifications`, `PATCH /notifications/{id}/read`
- `GET /reports/dashboard`
- `GET /reports/revenue`, `GET /reports/service-performance`, `GET /reports/expenses`, `GET /reports/inventory`, `GET /reports/branches`
- `GET /audit-logs`
