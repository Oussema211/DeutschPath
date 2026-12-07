# Deploying DeutschPath

Two supported targets:

| Target | Use | Cost |
|---|---|---|
| **Docker Compose** (any VM or a laptop) | demo on one machine, VPS | free / VPS price |
| **Render Blueprint** (`render.yaml`) | public URL for the demo and the defense | free tier |

Both use the same two production images built from `backend/Dockerfile` (Spring Boot, non-root JRE)
and `frontend/Dockerfile` (Angular build served by unprivileged nginx with a strict CSP). The CI
workflow (`.github/workflows/ci.yml`) builds both images on every push, so a green CI means they
still build.

---

## 1. Render (public URL)

### 1.1 Prerequisites

- The repository pushed to GitHub (`https://github.com/Oussema211/DeutschPath`).
- A free Render account connected to GitHub.
- A Gemini API key from [Google AI Studio](https://aistudio.google.com/apikey). Without one the app
  still runs, and the AI screens say they are unavailable.

### 1.2 Create the services

1. Render dashboard → **New → Blueprint** → choose the repository. Render reads `render.yaml` and
   proposes `deutschpath-db` (PostgreSQL 17), `deutschpath-api` and `deutschpath-web`.
2. It asks for the `sync: false` values. Use the service names to predict the URLs (if a name is
   taken Render adds a suffix, so check the real URL after the first deploy and correct it):

   | Service | Variable | Value |
   |---|---|---|
   | api | `CORS_ALLOWED_ORIGINS` | `https://deutschpath-web.onrender.com` |
   | api | `FRONTEND_URL` | `https://deutschpath-web.onrender.com` |
   | api | `GEMINI_API_KEY` | your key |
   | api | `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD` | the teacher/admin account (password ≥ 12 chars) |
   | api | `GOOGLE_CLIENT_ID` | optional; leave empty to hide Google sign-in |
   | web | `API_UPSTREAM` | `https://deutschpath-api.onrender.com` |
   | web | `API_HOST` | `deutschpath-api.onrender.com` |

3. **Apply**. The first build takes about 10 minutes (Maven + Angular). Flyway creates the schema and the
   content pack (114 lessons + 5 exams) is imported at API start.
4. Open `https://deutschpath-web.onrender.com`. Check:
   - `https://deutschpath-web.onrender.com/healthz` → `ok`
   - `https://deutschpath-api.onrender.com/actuator/health` → `{"status":"UP"}`
   - Sign in as the admin → `/admin/ai` → **Test connection** checks the Gemini key with one ~100-token call.
5. Google sign-in (optional): add `https://deutschpath-web.onrender.com` to the OAuth client's
   *Authorized JavaScript origins*.

### 1.3 How the pieces talk

```
Browser ──HTTPS──▶ deutschpath-web (nginx)
                     ├─ /           Angular build (cached, CSP)
                     └─ /api/**  ──HTTPS──▶ deutschpath-api (Spring Boot) ──▶ deutschpath-db (PostgreSQL)
                                                     └──HTTPS──▶ Google Gemini API (store=false)
```

The browser only ever talks to the web origin, so the refresh-token cookie (`HttpOnly; Secure;
SameSite=Strict; Path=/api/auth`) works and production needs no CORS. nginx sends
`Host: ${API_HOST}` and SNI to the API, because Render routes by host name.

### 1.4 Free-tier limits (worth saying at the defense)

- Free web services **sleep after 15 minutes idle**, and the first request then takes about 1 minute (Spring
  Boot start). Open the site a few minutes before the demo.
- The free PostgreSQL instance **expires after 30 days**. For longer use, take a paid plan or point the API at
  another PostgreSQL (e.g. Neon) with `DB_URL=jdbc:postgresql://HOST/DB?sslmode=require`, `DB_USER`
  and `DB_PASSWORD`.
- 512 MB RAM: `JAVA_TOOL_OPTIONS` uses SerialGC and a capped metaspace. If the API is killed for memory, use
  the *Starter* plan.
- Free services cannot use Render's private network, so the web front reaches the API through its
  public URL. Per-IP rate limits then see Render's egress address. On a paid plan, set
  `API_UPSTREAM=http://deutschpath-api:10000` and `API_HOST=$host` to use the private network.

### 1.5 Updates

`autoDeploy: true`: every push to `main` redeploys both services. Migrations run automatically
(Flyway, forward-only); content-pack edits are imported idempotently (ids derive from slugs).

---

## 2. Docker Compose (one machine)

```bash
cp .env.example .env     # set DB_PASSWORD, JWT_SECRET (openssl rand -base64 48), GEMINI_API_KEY, BOOTSTRAP_ADMIN_*
docker compose --profile app up -d --build
# web: http://localhost:8080 (WEB_PORT)   API: http://127.0.0.1:8088   DB: 127.0.0.1:5433
docker compose ps        # db, api, web all "healthy"
```

For a public VM put a TLS terminator (Caddy, Traefik or a cloud load balancer) in front of the `web`
container. Then set `REFRESH_COOKIE_SECURE=true`, `SPRING_PROFILES_ACTIVE=prod`,
`API_DOCS_ENABLED=false` and `CORS_ALLOWED_ORIGINS=https://your-domain`, and enable the HSTS line in
`frontend/nginx.conf`.

---

## 3. Production checklist

- [ ] `SPRING_PROFILES_ACTIVE` without `dev` (no `.env` loading, no dev code endpoint)
- [ ] strong `JWT_SECRET` (Render generates one)
- [ ] `REFRESH_COOKIE_SECURE=true` (HTTPS only)
- [ ] `CORS_ALLOWED_ORIGINS` / `FRONTEND_URL` = the real web origin
- [ ] `GEMINI_API_KEY` set; `/admin/ai` → Test connection passes
- [ ] paid Gemini key for real students (on the free tier Google may use requests to improve its products)
- [ ] `AI_MONTHLY_TOKEN_BUDGET` sized to the budget (default 30M tokens)
- [ ] `API_DOCS_ENABLED=false` once the defense is over
- [ ] database backups (Render paid plans: daily; Compose: `pg_dump` cron)
