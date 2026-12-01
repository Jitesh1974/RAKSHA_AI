# Cloudflare model endpoint and Vercel API

This temporary deployment intentionally runs without PostgreSQL or Neo4j.
Vercel serves `app.vercel:app`; it exposes only health checks and the
database-free `POST /api/v1/analyze` endpoint.

## 1. Publish llama.cpp through Cloudflare Tunnel

On the Docker model host, create a named Cloudflare Tunnel and add a published
application route with a hostname such as `llm.example.com`. Configure the
route service as `http://llm:8080`, then save the generated tunnel token only
in the model host's `.env` file:

```env
CLOUDFLARE_TUNNEL_TOKEN=<Cloudflare tunnel token>
LLAMA_API_KEY=<long random secret>
```

Start only the model and tunnel services:

```bash
docker compose -f docker-compose.yml -f docker-compose.cloudflare-tunnel.yml up -d llm cloudflared
```

Keep port 8080 unexposed. The tunnel is the public route. The llama.cpp server
uses `LLAMA_API_KEY`; the Vercel API sends the same value as a bearer token.

Verify the public model health endpoint:

```bash
curl -fsS https://llm.example.com/health
```

## 2. Configure Vercel

Import `Jitesh1974/RAKSHA_AI`, set the Root Directory to `JWT_BACKEND`, and
set the production variables below as Vercel Secrets:

```env
API_ACCESS_KEY=<different long random secret>
LLAMA_CPP_BASE_URL=https://llm.example.com/v1
LLAMA_CPP_API_KEY=<same value as LLAMA_API_KEY on the model host>
LLAMA_CPP_MODEL=raksha-qwen
LLM_PROVIDER_MESSAGE_AGENT=llama_cpp
LLM_PROVIDER_EXPLANATION_AGENT=llama_cpp
LLM_FALLBACK_PROVIDER=
LLAMA_CPP_TIMEOUT_SECONDS=45
LLAMA_CPP_MAX_TOKENS=256
LLAMA_CPP_TEMPERATURE=0.1
LLAMA_CPP_RETRY_COUNT=0
MAX_CONCURRENT_ANALYSES=1
MAX_CONCURRENT_LLM_REQUESTS=1
MAX_ANALYSIS_QUEUE_WAIT_SECONDS=30
```

Do not add `DATABASE_URL`, `POSTGRES_*`, or `NEO4J_*` in this temporary mode.

## 3. Verify the public API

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
