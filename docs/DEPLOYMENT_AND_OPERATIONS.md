# VehicleCare 360 — Setup, Deployment, Operations & Roadmap

## 1. Local Setup Instructions
### Option A: Local Java 21 + Node + PostgreSQL (Verified Locally)
1. Ensure PostgreSQL is running on `localhost:5432` with database `vehiclecare360` and user `vehiclecare`.
2. Start the backend (`dev` profile seeds demo org/branch, 6 role accounts, brands, services, wash packages, and spare parts):
   ```bash
   cd backend
   SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run
   ```
3. Start the frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
4. Open `http://localhost:5173`.

### Option B: Docker Compose
```bash
cp .env.example .env
# Edit .env and set strong DB_PASSWORD and JWT_SECRET
docker compose up --build
```
Frontend runs on `http://localhost:3000`, backend on `http://localhost:8080`, Swagger UI at `http://localhost:8080/swagger-ui.html`.

## 2. Admin Account Creation (Production / Non-Dev)
In production (`SPRING_PROFILES_ACTIVE=prod`), demo seed data is disabled. To bootstrap the initial Organization, Primary Branch, and Owner account:
```bash
export VC360_BOOTSTRAP_ENABLED=true
export VC360_BOOTSTRAP_ORG_NAME="Your Service Centre"
export VC360_BOOTSTRAP_BRANCH_NAME="Main Branch"
export VC360_BOOTSTRAP_ADMIN_NAME="Owner Name"
export VC360_BOOTSTRAP_ADMIN_EMAIL="owner@yourdomain.com"
export VC360_BOOTSTRAP_ADMIN_PASSWORD="StrongPassword123!"
```
Start the backend once; `BootstrapAdminRunner` runs only when `organizations` is empty. Disable `VC360_BOOTSTRAP_ENABLED=false` afterward.

## 3. Cloud Deployment Architecture (GCP Free Plan A & AWS Ready)
### GCP Always Free Plan A (Implemented)
- **Frontend**: **Firebase Hosting** (`frontend/firebase.json`, global CDN + automatic HTTPS, `/api/**` rewritten to Cloud Run `vehiclecare360-api` in `us-central1`).
- **Backend**: **Google Cloud Run** (`us-central1`, Always Free tier, Java 21 slim container, `SPRING_PROFILES_ACTIVE=prod`).
- **Database**: **Neon Postgres** (`aws-us-east-1`, Postgres 17): pooled connection string for runtime HikariCP (`DB_JDBC_URL`) and direct unpooled connection string for Flyway migrations (`FLYWAY_JDBC_URL`).
- **Object Storage**: **Google Cloud Storage** (`GcsStorageService` when `STORAGE_PROVIDER=gcs`, `us-central1` 5 GB Always Free bucket).

### AWS Alternative Blueprint
- **Compute**: AWS ECS Fargate (backend container + ALB with HTTPS/ACM TLS termination; frontend static bundle on S3 + CloudFront or Nginx ECS task).
- **Database**: Amazon RDS for PostgreSQL 16+ (Multi-AZ in production, automated snapshots, encrypted at rest).
- **Object Storage**: Amazon S3 private bucket for job card photos and receipts (`STORAGE_PROVIDER=s3`, IAM task role access).
- **Secrets & Logs**: AWS Secrets Manager (`JWT_SECRET`, `DB_PASSWORD`) and CloudWatch Logs.

## 4. Database Backup & Restore
```bash
chmod +x scripts/backup-db.sh scripts/restore-db.sh
./scripts/backup-db.sh
./scripts/restore-db.sh ./backups/vehiclecare360_YYYYMMDD_HHMMSS.dump
```

## 5. Test Execution Instructions
- **Backend Unit & Integration Tests** (requires PostgreSQL `vehiclecare360_test` database):
  ```bash
  cd backend && mvn test
  ```
- **Frontend Build & Vitest Component Tests**:
  ```bash
  cd frontend && npm run build && npm test
  ```

## 6. Known Limitations
- **External S3 Upload Driver**: Currently `LocalFileStorageService` persists files locally with strict MIME/path checks; production S3 SDK integration should be wired to the `StorageService` interface when deploying to AWS S3.
- **Automated WhatsApp / SMS Delivery**: Not simulated; uses user-initiated WhatsApp Web share links (`wa.me`) and documents explicit provider configuration (`WHATSAPP_ENABLED`).
- **GST Statutory Filing / E-Invoicing**: Generates GST-formatted invoices (CGST/SGST/IGST), credit notes, and PDFs; does not directly file GSTR-1/IRN to the GST portal. Verify tax configurations with a qualified tax professional before statutory use.
- **Docker Local Verification**: `docker` CLI was not installed on the build host, so containers were verified via `mvn test` and `npm run build` directly rather than `docker compose up`.

## 7. Future Development Roadmap
1. PostgreSQL Row-Level Security (RLS) policies for defense-in-depth multi-tenant SaaS isolation.
2. Direct AWS S3 `S3StorageService` implementation with short-lived presigned URLs.
3. Approved WhatsApp Business Cloud API template notifications for service reminders and invoice delivery.
4. Barcode/QR scanner camera integration in React for faster spare-parts issue and stock-take.
5. Automated E-Invoice (IRN/QR) & GSTR export adapter.
