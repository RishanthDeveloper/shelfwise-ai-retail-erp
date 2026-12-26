# ShelfWise ERP — AI-Powered Smart Shelf Management

> **Before deploying:** Replace `https://YOUR-RENDER-BACKEND.onrender.com` in [`frontend/vercel.json`](frontend/vercel.json) with your actual Render `shelfwise-api` URL, then configure `CORS_ALLOWED_ORIGINS` and `APP_BASE_URL` on Render to match your Vercel domain. See [DEPLOYMENT.md](DEPLOYMENT.md) for the full step-by-step guide.

ShelfWise ERP is a production-ready retail inventory, dynamic pricing, fraud detection, and B2B wholesale platform built with **Spring Boot 3.2.5 (Java 17)**, **FastAPI + NumPy/XGBoost/Scikit-Learn**, and **Vite + Vanilla JS**.

---

## Live Demo

- **Frontend (Vercel):** `https://your-shelfwise-app.vercel.app` *(update after linking Vercel)*
- **Backend API (Render):** `https://your-shelfwise-api.onrender.com` *(update after deploying Blueprint)*

---

## Architecture

```mermaid
flowchart LR
    U[Browser / Vercel Frontend<br/>Vite + Chart.js] -->|/api/* rewrite| API[shelfwise-api<br/>Spring Boot 3.2.5 / Java 17]
    API -->|JDBC SSL + Pooler| DB[(Supabase PostgreSQL<br/>Flyway V1..V4)]
    API -->|X-ML-API-Key + 30s retry| ML[shelfwise-ml<br/>FastAPI + NumPy DQN]
    API -->|HTTPS Bearer| RES[Resend Email API]
```

---

## Features

| Module | Stack / Algorithm | Description |
|---|---|---|
| **Authentication & RBAC** | Spring Security, HS256 JWT, BCrypt, Bucket/Window Rate Limiter | Stateless JWT auth, role-based access (`ADMIN`, `STORE_MANAGER`, `AI_ANALYST`, `INVENTORY_CLERK`), 10 req/min IP rate limit |
| **Email Verification & Reset** | Resend REST API (`WebClient`) + SHA-256 `email_tokens` | Account verification (`/?verify=`) and password reset (`/?reset=`) with console fallback in dev |
| **Dynamic Pricing Advisor** | Pure NumPy DQN (`dqn_weights.npz`) + XGBoost | Recommends optimal markdown (`HOLD_PRICE`, `MILD_DISCOUNT`, `DISCOUNT`, `DEEP_DISCOUNT`) with Q-value chart |
| **Fraud & Anomaly Detection** | Scikit-Learn Isolation Forest + Heuristic Fallback | Real-time transaction risk scoring (`LOW` to `CRITICAL`) and flagged ledger |
| **Inventory & Expiry Alerts** | Spring Data JPA + Flyway | SKU tracking, low-stock & expiry alerts, waste value estimation |
| **B2B Wholesale Orders** | Spring Data JPA | Bulk order tracking across retailer tiers (`SMALL` to `ENTERPRISE`) |

---

## Repository Layout

```text
├── backend/          # Spring Boot 3.2.5 (Java 17) REST API, Flyway migrations, Dockerfile
├── ml-service/       # FastAPI inference server (NumPy DQN, XGBoost, Isolation Forest), Dockerfile
├── frontend/         # Vite 5 + Vanilla JS SPA, Chart.js, vercel.json
├── .github/workflows # GitHub Actions CI (backend verify, ml-service pytest, frontend build)
├── docker-compose.yml
├── render.yaml       # Render Blueprint (shelfwise-api + shelfwise-ml)
├── DEPLOYMENT.md     # Supabase + Render + Resend + Vercel deployment guide
└── .env.example
```

---

## Local Quick Start

### Option 1: Docker Compose (PostgreSQL + ML Service + Backend)

```bash
cp .env.example .env
docker compose up --build
```

Then start the frontend dev server (proxying `/api` to `http://localhost:8080`):

```bash
cd frontend
npm install
npm run dev
```

### Option 2: Manual (H2 Dev Profile — no Postgres required)

1. **ML Service (optional — backend has built-in rule-based fallback):**
   ```bash
   cd ml-service
   pip install -r requirements-dev.txt
   python train_all.py
   uvicorn main:app --reload --port 8000
   ```
2. **Backend (H2 in-memory DB + Flyway):**
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```
3. **Frontend:**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

---

## Demo Credentials

Seeded via Flyway (`V2__seed_data.sql` + `V3__bcrypt_seed_passwords.sql` + `V4__email_verification.sql`), all pre-verified:

| Role | Email | Username | Password |
|---|---|---|---|
| `ADMIN` | `admin@shelfwise.ai` | `admin` | `admin123` |
| `STORE_MANAGER` | `manager@shelfwise.ai` | `manager` | `manager123` |
| `AI_ANALYST` | `analyst@shelfwise.ai` | `analyst` | `analyst123` |
| `INVENTORY_CLERK` | `clerk@shelfwise.ai` | `clerk` | `clerk123` |

---

## Environment Variables

| Variable | Service | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `backend` | `dev` (H2) or `prod` (Supabase Postgres, SSL, no Swagger/H2) |
| `SPRING_DATASOURCE_URL` | `backend` | Supabase Session Pooler JDBC URL (`?sslmode=require&prepareThreshold=0`) |
| `SPRING_DATASOURCE_USERNAME` | `backend` | Database username |
| `SPRING_DATASOURCE_PASSWORD` | `backend` | Database password |
| `JWT_SECRET` | `backend` | HS256 signing key (minimum 32 bytes) |
| `CORS_ALLOWED_ORIGINS` | `backend` | Comma-separated allowed origins (e.g. Vercel URL) |
| `RESEND_API_KEY` | `backend` | Resend API key (empty in dev logs links to console) |
| `MAIL_FROM` | `backend` | Sender address (`onboarding@resend.dev` or verified domain) |
| `APP_BASE_URL` | `backend` | Frontend base URL for verification/reset links |
| `ML_SERVICE_URL` | `backend` | URL of `shelfwise-ml` service |
| `ML_API_KEY` | `backend`, `ml-service` | Shared secret sent via `X-ML-API-Key` header |
| `PORT` | `backend`, `ml-service` | HTTP port injected by Render (`8080` / `8000` default) |

---

## API Overview

- **Public:** `POST /api/auth/login`, `POST /api/auth/register`, `GET /api/auth/verify`, `POST /api/auth/resend-verification`, `POST /api/auth/forgot-password`, `POST /api/auth/reset-password`, `GET /actuator/health`
- **Authenticated (`Authorization: Bearer <jwt>`):**
  - `GET /api/dashboard/summary`
  - `GET|POST|PUT|DELETE /api/products/**`
  - `GET|POST|PATCH /api/alerts/**`
  - `POST /api/ai/recommend`
  - `POST|GET /api/fraud/**`
  - `GET|POST|PATCH /api/b2b/**`
  - `GET /api/analytics`
  - `GET /api/auth/me`
  - `PATCH /api/auth/users/{id}/role` (`ADMIN` only)
