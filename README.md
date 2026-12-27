# Krikbuzz Live

A real-time, mobile-first cricket match centre with AI commentary, over predictions, moderated fan chat, grounded match Q&A, offline PWA support, and Redis-backed horizontal WebSocket scaling.

**Tech stack:** React 19 + Vite + Tailwind CSS v4 + PWA · Java 21 + Spring Boot 3.4.5 + Native WebSockets · MongoDB · Redis Pub/Sub (optional for multi-instance scaling) · Gemini / Groq / OpenRouter (with deterministic grounded fallbacks).

---

## Architecture

```
Mobile / Desktop Browser (React PWA + Service Worker + localStorage offline cache)
        │ REST (/api/**) & Native WebSocket (/ws?matchId=<id>&since=<seq>)
        ▼
  Nginx Load Balancer (optional in docker-compose for G1)
     ├── Spring Boot Instance #1 (runs always-live `demo` simulator every 2.5s)
     └── Spring Boot Instance #2 (WebSocket hub peer)
            │
            ├── Redis Pub/Sub (`krikbuzz:match:<id>`) — enabled with REDIS_ENABLED=true
            ├── MongoDB (users, matches, counters, balls, predictions, chat_messages, innings_summaries)
            └── Async AI Worker Pool (Gemini / Groq / OpenRouter + grounded fallback)
```

---

## Quick Start (Local Development)

### Prerequisites
- Java 21
- MongoDB running on `mongodb://localhost:27017`
- Node.js 20+ (tested on Node 24)

### 1. Start Backend (Spring Boot)
```powershell
cd backend
$mvn = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (!$mvn) {
    $mvn = (Get-ChildItem "$HOME\.m2\wrapper" -Recurse -Filter mvn.cmd -ErrorAction SilentlyContinue | Select-Object -First 1).FullName
}
if (!$mvn) { throw "Install Maven and add its bin folder to PATH." }
& $mvn "-Dmaven.repo.local=$HOME\.m2\repository" spring-boot:run
```
Backend starts on `http://localhost:8080`, seeds the `admin` user (`admin@krikbuzz.live` / `Admin@12345`), seeds the always-live `demo` match (`India vs Australia`, 5 overs/innings, 1 ball every 2.5s looping forever), and seeds a secondary `ipl-classic` match.

### 2. Start Frontend (React + Vite)
Open a second PowerShell terminal in the project root. Use `npm.cmd` to avoid PowerShell script restrictions.
```powershell
cd frontend
npm.cmd install
npm.cmd run dev
```
Open `http://localhost:5173`. Vite proxies `/api` and `/ws` directly to `http://localhost:8080`.

### 3. Enable Live LLM Commentary, Moderation & Q&A
Copy `.env.example` to `.env` (never commit `.env` — it is in `.gitignore`) and set **any one** API key:
- **Gemini (recommended):** set `GEMINI_API_KEY=<your-key>` (default model `gemini-flash-latest`)
- **Groq (ultra-fast):** set `GROQ_API_KEY=<your-key>` (default model `qwen/qwen3.8-27b`)
- **OpenRouter:** set `OPENROUTER_API_KEY=<your-key>` (default model `meta-llama/llama-3.1-8b-instruct:free`)

Then run:
```powershell
.\start-live.ps1
```
Verify live AI is active by checking `GET /api/health` → `"aiProvider"` should report `"gemini"`, `"groq"`, or `"openrouter"` instead of `"fallback"`.

### 4. Deploy to a Single Public Live Link (Render or Railway)
Because automated tests expect the web UI, REST API (`/api/**`), and native WebSocket (`/ws`) on the same URL, the root [`Dockerfile`](Dockerfile) builds the React PWA and embeds it inside Spring Boot so **one service serves everything on one HTTPS/WSS origin**:

1. **Database — MongoDB Atlas (free M0 cluster):**
   - Create a cluster on [MongoDB Atlas](https://www.mongodb.com/atlas), add a database user, allow network access (`0.0.0.0/0` for Render/Railway free tier), and copy the URI:
     `mongodb+srv://<user>:<password>@<cluster>.mongodb.net/krikbuzz_live`
2. **Optional G1 Scaling — Upstash Redis (free tier):**
   - Create a database on [Upstash](https://upstash.com/), copy its `rediss://default:<password>@<host>:6379` URL, and set `REDIS_ENABLED=true` + `REDIS_URL=<url>`.
3. **Deploy on Render (recommended):**
   - Push this folder to GitHub.
   - In Render → **New → Blueprint** → select the repo (reads [`render.yaml`](render.yaml) automatically).
   - Fill in the prompted secret env vars: `MONGODB_URI`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, and at least one of `GEMINI_API_KEY` / `GROQ_API_KEY` / `OPENROUTER_API_KEY`. (`JWT_SECRET` is auto-generated securely!)
4. **Or deploy on Railway:**
   - Push to GitHub → **New Project → Deploy from GitHub repo** (uses [`railway.toml`](railway.toml) + root `Dockerfile`).
   - Add the same env vars (`MONGODB_URI`, `JWT_SECRET`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, and LLM API key).
5. **Verify your live link:**
   ```bash
   BASE_URL=https://your-app.onrender.com ADMIN_EMAIL=your-admin@email ADMIN_PASSWORD=your-strong-pass node tests/contract-test.mjs
   BASE_URL=https://your-app.onrender.com ADMIN_EMAIL=your-admin@email ADMIN_PASSWORD=your-strong-pass node tests/load-test-50ws.mjs
   ```

### 5. Run Multi-Instance Docker Stack Locally (G1: 2 backend instances + Redis Pub/Sub)
```bash
cp .env.example .env
# Optional: add GEMINI_API_KEY, GROQ_API_KEY, or OPENROUTER_API_KEY
docker compose up --build
```
Open `http://localhost`.

---

## Required API & WebSocket Contract

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/api/health` | Public | `{ "status": "ok", "wsConnections": N, "aiProvider": "..." }` |
| `POST` | `/api/auth/signup` | Public | `{ email, password, name }` → `201 { token, user }` (always role `fan`) |
| `POST` | `/api/auth/login` | Public | `{ email, password }` → `200 { token, user }` |
| `GET` | `/api/matches` | Public | `{ matches: [...] }` including always-live `demo` |
| `GET` | `/api/matches/:id` | Public | Full match metadata, computed scorecard, innings summaries |
| `GET` | `/api/matches/:id/balls?since=<seq>` | Public | `{ balls: [...] }` strictly after `seq`, ascending |
| `WS` | `/ws?matchId=<id>&since=<seq>` | Public | Native WebSocket; replays missed balls before live ones; `"type": "ball"`, increasing `"seq"` |
| `POST` | `/api/matches/:id/predictions` | Bearer | `{ innings, over, bucket }` where bucket ∈ `0-5`, `6-10`, `11+` |
| `GET` | `/api/matches/:id/predictions/me` | Bearer | Fan's picks & outcomes |
| `GET` | `/api/matches/:id/leaderboard` | Public | Live ranked standings (10 exact, 3 adjacent) |
| `GET` | `/api/matches/:id/chat?limit=50` | Public | Recent chat history |
| `POST` | `/api/matches/:id/chat` | Bearer | `{ text }` — 5 msgs / 10s (`429`), AI moderation (`422`) |
| `POST` | `/api/matches/:id/ask` | Public | `{ question }` → `{ answer, grounded, source, citations }` |
| `POST` | `/api/matches/:id/simulate` | **Admin** | `{ action: "step" \| "start" \| "stop" \| "reset" }` (`401`/`403` otherwise) |

---

## Verification & Tests

### Unit Tests (Spring Boot / JUnit 5)
```powershell
cd backend
mvn test
```
Covers:
- `ScorecardServiceTest`: wides, no-balls, leg-byes, legal overs, batter balls faced, bowler runs conceded, run rate.
- `PredictionServiceTest`: bucket mapping (`0-5`, `6-10`, `11+`) and exact/adjacent/miss scoring (`10 / 3 / 0`).
- `AskMatchGroundingTest`: exact DB answers, numeric hallucination verifier rejection, out-of-scope refusals.
- `ModerationAndRateLimitTest`: sliding-window 5/10s rate limit and abuse moderation vs cricket banter.
- `WsClientSessionReplayTest`: race-free replay-before-live state machine and overlapping `seq` deduplication.

### Contract & Load Tests (Live Server)
```bash
# Verify every required REST + WebSocket contract requirement
BASE_URL=http://localhost:8080 node tests/contract-test.mjs

# Verify 50 concurrent WebSocket clients receive every ball in < 1 second
BASE_URL=http://localhost:8080 node tests/load-test-50ws.mjs
```

---

## Walkthrough Prep (Key Design Questions)

### 1. How does a reconnecting fan get every missed ball in order without duplicates or gaps?
- Every delivery gets a **strictly increasing per-match integer `seq`** generated via MongoDB's atomic `findAndModify` on the `counters` collection. Even when the `demo` match loops to a new round, `seq` keeps increasing.
- The WebSocket client tracks `lastSeq` and reconnects to `/ws?matchId=demo&since=<lastSeq>`.
- On the server, `MatchWebSocketHandler.afterConnectionEstablished()` registers `WsClientSession` in the match room **before** querying MongoDB.
- While replaying missed balls (`seq > since` sorted ascending), any live ball arriving from `MatchEventBus` is buffered inside `pendingLive` rather than sent directly.
- Once DB replay finishes, `finishReplay()` flushes buffered balls where `seq > lastSentSeq`, then switches to `LIVE` mode. Future live balls with `seq <= lastSentSeq` are ignored.
- This guarantees **zero missed balls, zero duplicates, and strict ascending order**.

### 2. How do you stop the AI from inventing stats?
Three-layer anti-hallucination guardrail in `AskMatchService`:
1. **Deterministic DB Fact Sheet:** Every stat (runs, wickets, overs, SR, economy, top scorer, top bowler, boundaries, extras) is computed purely from persisted `balls` documents. The LLM never receives raw guesswork.
2. **Out-of-Scope Refusal:** Questions about weather, umpires, career history, future predictions, etc. are explicitly refused.
3. **Post-Generation Numeric Verifier:** Every number emitted by the LLM is extracted via regex and verified against the serialized JSON fact sheet (plus numbers in the question). If any number is not present, the LLM output is rejected and we fall back to the deterministic DB answer.

### 3. What breaks first at 100,000 concurrent fans?
1. **Single-JVM WebSocket fan-out & file descriptors:** 100k TCP sockets + outbound JSON serialization on one instance exhausts memory/CPU/epoll limits. *Fix:* horizontal pods behind an L4/L7 load balancer, Redis Pub/Sub (or Kafka/NATS) backbone, pre-serialize the JSON payload **once** per ball (already done!), and batch/fan-out via hierarchical edge relay nodes or WebSocket gateways.
2. **MongoDB replay thundering herd:** If a CDN blip drops 50k fans and all reconnect with `since=<seq>` at the same second, 50k Mongo queries hit the DB simultaneously. *Fix:* keep the last N balls (e.g., 200) in a Redis sorted set (`ZRANGEBYSCORE`) or in-memory ring buffer per node + jittered exponential backoff on client reconnects (already implemented in `useMatchSocket.js`!).
3. **In-memory rate limiter:** `RateLimitService` uses a local `ConcurrentHashMap`, so across N pods a user gets `N × 5` messages per 10s. *Fix:* move sliding-window counter to Redis (Lua script / sorted set).
4. **Full scorecard recomputation on every ball:** Re-reading all round balls per tick slows down for long Test/ODI innings. *Fix:* maintain an incrementally updated materialized scorecard document in MongoDB/Redis cached per match `seq`.
5. **External LLM rate limits & latency:** Sending 100k `/ask` calls or per-ball commentary calls straight to an LLM hits quota immediately. *Fix:* async queue for commentary (1 call per ball, never per fan!), semantic/FAQ response cache for `/ask` keyed by `(matchId, seq, normalizedQuestion)`, and deterministic fallback.

---

## Bonus Features Included
- **PWA Offline Scorecard:** `manifest.json`, Service Worker (`sw.js`), and `localStorage` snapshot cache allow offline scorecard viewing with an automatic catch-up banner.
- **Wicket Push Notifications:** Opt-in browser/Service-Worker notification alert whenever a live wicket falls.
- **Voice "Ask the match":** Web Speech API microphone button + SpeechSynthesis read-aloud button inside the Q&A widget.
#   K r i k b u z z - L i v e 
 
 
