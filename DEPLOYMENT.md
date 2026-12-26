# ShelfWise ERP — Production Deployment Guide

This guide walks through deploying ShelfWise ERP across:
- **Database**: Supabase (Managed PostgreSQL)
- **Backend & ML Microservice**: Render (Docker Web Services via `render.yaml`)
- **Transactional Email**: Resend
- **Frontend**: Vercel (Vite static build with `/api` rewrite proxy)

---

## 1. Set Up Supabase (PostgreSQL)

1. Create a new project in [Supabase](https://supabase.com/dashboard).
2. Open **Project Settings → Database** (or click **Connect** in the top bar).
3. Select the **Session Pooler** connection string (**port `5432`**).
   > **Important:** Do **not** use the Direct connection (`db.<ref>.supabase.co`). Supabase free-tier direct connections are IPv6-only, while Render free web services run on IPv4. The **Session Pooler** supports IPv4 and Flyway migrations cleanly.
4. Convert the pooler URI into a JDBC URL with SSL and `prepareThreshold=0` (required for PgBouncer/Supabase pooler compatibility):
   ```text
   jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require&prepareThreshold=0
   ```
5. Note your pooler username (e.g. `postgres.<project-ref>`) and database password.
   Flyway will automatically run `V1__schema.sql` through `V4__email_verification.sql` on first boot.

---

## 2. Configure Resend (Email Verification & Password Reset)

1. Create an API key in [Resend](https://resend.com/api-keys).
2. **Domain verification note:**
   - Using `MAIL_FROM=onboarding@resend.dev` works immediately for testing, **but Resend only delivers to the email address you used to sign up for Resend**.
   - To send verification and password-reset emails to any user, add and verify your own domain in Resend (DNS `TXT` / `DKIM` records) and set `MAIL_FROM=no-reply@yourdomain.com`.

---

## 3. Deploy Backend & ML Service on Render

1. Push this repository to GitHub.
2. In the [Render Dashboard](https://dashboard.render.com/), click **New → Blueprint** and select your repository (`render.yaml` is at the repo root).
3. Render will create two Docker web services:
   - `shelfwise-ml` (rootDir: `ml-service`, health check: `/health`)
   - `shelfwise-api` (rootDir: `backend`, health check: `/actuator/health`)
4. Open the `shelfwise-ml` service, copy its public URL (`https://shelfwise-ml-xxxx.onrender.com`), then in `shelfwise-api` -> Environment set `ML_SERVICE_URL` to that exact URL and save.
   > **Note:** Render free services cannot use private networking, so the public `https` URL must be used.
5. Fill in the remaining `sync: false` environment variables on Render:
   - On **`shelfwise-ml`**:
     - `ML_API_KEY`: a strong random shared secret (e.g. `openssl rand -hex 32`)
   - On **`shelfwise-api`**:
     - `SPRING_DATASOURCE_URL`: your Supabase Session Pooler JDBC URL
     - `SPRING_DATASOURCE_USERNAME`: `postgres.<project-ref>`
     - `SPRING_DATASOURCE_PASSWORD`: your Supabase DB password
     - `JWT_SECRET`: random string **at least 32 bytes** (e.g. `openssl rand -base64 32`)
     - `RESEND_API_KEY`: your Resend API key
     - `ML_API_KEY`: the **same** value set on `shelfwise-ml`
     - `CORS_ALLOWED_ORIGINS`: temporary placeholder until Vercel is linked (e.g. `http://localhost:5173`)
     - `APP_BASE_URL`: temporary placeholder until Vercel is linked (e.g. `http://localhost:5173`)
6. Wait for both services to pass their health checks, and copy the `shelfwise-api` URL (e.g. `https://shelfwise-api-xxxx.onrender.com`).

---

## 4. Link Frontend on Vercel & Update URLs

1. Replace `https://YOUR-RENDER-BACKEND.onrender.com` in [`frontend/vercel.json`](frontend/vercel.json) with your actual `shelfwise-api` Render URL, commit, and push.
2. In [Vercel](https://vercel.com/new), import the repository with **Root Directory** set to `frontend` (Framework Preset: `Vite`, Build Command: `npm run build`, Output Directory: `dist`).
3. Once Vercel assigns your production domain (e.g. `https://shelfwise-erp.vercel.app`), go back to Render → **`shelfwise-api` → Environment** and update:
   - `CORS_ALLOWED_ORIGINS`: `https://shelfwise-erp.vercel.app` (comma-separated if you have preview/custom domains)
   - `APP_BASE_URL`: `https://shelfwise-erp.vercel.app`
4. Trigger a manual deploy / restart of `shelfwise-api` so the updated environment variables take effect.

---

## 5. Troubleshooting

| Symptom | Likely Cause | Fix |
|---|---|---|
| `Connection refused` or `Network is unreachable` to Supabase | Used Direct DB host instead of Session Pooler | Switch `SPRING_DATASOURCE_URL` to the **Session Pooler** host (`*.pooler.supabase.com:5432`) |
| `prepared statement "S_1" already exists` | PgBouncer transaction/pooler state | Ensure `prepareThreshold=0` is in the JDBC URL (and `application-prod.yml` sets `prepareThreshold: 0`) |
| `JWT_SECRET must be configured and at least 32 bytes` | Short or missing `JWT_SECRET` | Generate a ≥32-character secret (`openssl rand -base64 32`) |
| First dashboard load takes 20–40s | Render free instance cold start | Expected on free tier; the UI shows *"Waking up the server…"* after 3s |
| `403` / CORS error from Vercel | `CORS_ALLOWED_ORIGINS` mismatch | Set `CORS_ALLOWED_ORIGINS` to your exact Vercel URL (`https://...` without trailing slash) |
| Emails not arriving in production | Using `onboarding@resend.dev` for external recipients | Verify a custom domain in Resend and update `MAIL_FROM` |
| Backend shows ML fallback / ML badge not live | `ML_SERVICE_URL` is wrong or missing, or `ML_API_KEY` differs between the two services | Verify `ML_SERVICE_URL` is set to `shelfwise-ml`'s public `https` URL, `ML_API_KEY` matches on both services, and check `shelfwise-ml` `/health` |
