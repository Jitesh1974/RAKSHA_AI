# Cloudflare Workers AI and Vercel API

This temporary deployment intentionally runs without PostgreSQL or Neo4j.
Vercel serves `app.vercel:app`; it exposes only health checks and the
database-free `POST /api/v1/analyze` endpoint.

## Configure Cloudflare Workers AI

Create a Cloudflare API token that has permission to invoke Workers AI, then
keep it only in Vercel. The backend calls Cloudflare's official
OpenAI-compatible base URL directly; no DNS zone, Cloudflare Tunnel, model
host, or local Wi-Fi address is required.

```text
https://api.cloudflare.com/client/v4/accounts/<account-id>/ai/v1
```

## Configure Vercel

Import `Jitesh1974/RAKSHA_AI`, set the Root Directory to `JWT_BACKEND`, and
set the production variables below as Vercel Secrets:

```env
API_ACCESS_KEY=<different long random secret>
LLM_PROVIDER_MESSAGE_AGENT=cloudflare_workers_ai
LLM_PROVIDER_EXPLANATION_AGENT=cloudflare_workers_ai
LLM_FALLBACK_PROVIDER=
CLOUDFLARE_ACCOUNT_ID=b5019e08afbcc87b6a3cd88c9ba5dcee
CLOUDFLARE_API_TOKEN=<Cloudflare Workers AI API token>
CLOUDFLARE_MODEL=@cf/qwen/qwen3.8-27b
CLOUDFLARE_TIMEOUT_SECONDS=45
CLOUDFLARE_MAX_TOKENS=256
CLOUDFLARE_TEMPERATURE=0.1
CLOUDFLARE_RETRY_COUNT=0
CLOUDFLARE_REJECT_IF_BUSY=true
MAX_CONCURRENT_ANALYSES=1
MAX_CONCURRENT_LLM_REQUESTS=1
MAX_ANALYSIS_QUEUE_WAIT_SECONDS=30
```

Do not add `DATABASE_URL`, `POSTGRES_*`, or `NEO4J_*` in this temporary mode.

## Verify the public API

```bash
curl -fsS https://<your-vercel-domain>/health/ready
curl -X POST https://<your-vercel-domain>/api/v1/analyze \
  -H 'Content-Type: application/json' \
  -H 'X-API-Key: <API_ACCESS_KEY>' \
  -d '{"event_id":"event-123456","source_app":"com.whatsapp","message_text":"hello","timestamp":"2026-12-01T00:00:00Z"}'
```

The Android client must call the Vercel hostname and include `X-API-Key`.
Replace this temporary key-based protection with device authentication before a
public release.
