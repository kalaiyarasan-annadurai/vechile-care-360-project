# VehicleCare 360 — Test Plan

## 1. Test Pyramid
1. **Backend Unit Tests (JUnit 5 + Mockito)**:
   - Job card state machine valid & invalid transitions.
   - GST calculation engine (`BigDecimal` rounding, intra-state CGST+SGST vs inter-state IGST, discounts, invoice totals).
   - Inventory stock movement math & negative-stock guards.
   - Registration number normalization.
2. **Backend Integration & API Tests (Spring Boot Test + MockMvc + Real PostgreSQL)**:
   - Full persistence with Flyway migrations against PostgreSQL.
   - All 20 acceptance scenarios executed against live backend APIs.
   - **Authorization Tests**: Verify `MECHANIC` receives `403` on financial reports, invoices, payments, expenses, and employee management; `WASHER` receives `403` on billing/inventory.
   - **Tenant Isolation Tests**: Create Org A and Org B; verify Org A token cannot read/update Org B customers, vehicles, job cards, invoices, or wash bookings.
   - **Payment Idempotency Tests**: Repeated payment submission with same `Idempotency-Key` does not duplicate payment rows.
3. **Frontend Component & Workflow Tests (Vitest + React Testing Library)**:
   - Login flow, role-based navigation visibility.
   - Language switcher (`en` <-> `ta`) rendering translated strings.
   - Customer/Vehicle search and Job Card creation forms with Zod validation.
4. **End-to-End Browser Tests (Playwright)**:
   - Critical end-to-end user journeys on desktop & mobile viewports against running backend + frontend + PostgreSQL.

## 2. Acceptance Scenarios Checklist (20 Scenarios)
1. Register new customer.
2. Register two vehicles for same customer.
3. Create job card for one vehicle.
4. Record complaints and diagnosis.
5. Assign mechanic.
6. Approve estimate.
7. Record repairs and parts consumed (verifying stock deduction).
8. Complete quality inspection.
9. Generate GST invoice.
10. Record partial payment.
11. Record remaining payment.
12. Deliver vehicle.
13. Search same vehicle again.
14. Confirm full previous service history is available.
15. Create wash booking for another vehicle.
16. Complete wash workflow and generate billing.
17. Confirm mechanic cannot access restricted financial info.
18. Confirm Org A cannot access Org B records.
19. Confirm mobile and desktop layouts work without horizontal overflow.
20. Confirm English and Tamil switching works.
