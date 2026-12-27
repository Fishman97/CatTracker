# CatTracker server

Lightweight HTTP API built with FastAPI and SQLite. The database is created
automatically at `data/cat_tracker.db` and remains persistent when the
container is rebuilt.

## Start

Create the local environment file and choose two different long random tokens:

```bash
cp .env.example .env
```

Configure two different random values in `.env`:

```text
TRACKER_API_TOKEN=write-only-token-used-by-the-firmware
READER_API_TOKEN=read-only-token-used-by-the-app-and-dashboard
```

Then start the server:

```bash
cd server
docker compose up --build -d
```

Health check:

```bash
curl http://localhost:8000/health
```

Web dashboard:

```text
http://SERVER_LOCAL_IP:8000/
```

Interactive API documentation:

```text
http://localhost:8000/docs
```

## API

Writing positions requires this header:

```text
X-Tracker-Token: replace-with-the-configured-token
```

All tracker reads and daily history requests require the separate reader header.

```text
X-Reader-Token: replace-with-the-configured-reader-token
```

The dashboard asks for this token and retains it only for the current browser
session. The Android app includes its local reader token in each API request.
Position payloads may include a six-digit hexadecimal `color`, such as
`#2F80ED`. The server validates and stores it; older firmware without this
field receives the default `#1E7457` color.

Latest position:

```bash
curl -H 'X-Reader-Token: your-reader-token' \
  http://localhost:8000/api/trackers/tracker-1/latest
```

Position history with a configurable maximum result count:

```bash
curl -H 'X-Reader-Token: your-reader-token' \
  'http://localhost:8000/api/trackers/tracker-1/locations?limit=100'
```

The most recent tracker positions received within a UTC interval, returned in
chronological order up to the configurable limit:

```bash
curl -H 'X-Reader-Token: your-reader-token' \
  'http://localhost:8000/api/locations/history?from=2026-08-08T00%3A00%3A00Z&to=2026-08-09T00%3A00%3A00Z'
```

The Android history screen converts the selected local calendar day to the
corresponding UTC interval before calling this endpoint.

## Database management

```bash
docker compose exec api python manage_db.py stats
docker compose exec api python manage_db.py latest
docker compose exec api python manage_db.py purge --days 30
```

Stop the server without deleting the database:

```bash
docker compose down
```

Avoid `docker compose down -v`. The current database is stored in
`server/data`, but that command can be confused with configurations that use
Docker-managed volumes.

## Remote HTTPS access

Keep the API private. With Compose, set `CATTRACKER_LISTEN=127.0.0.1:8000` in the local environment file before starting. The default remains port 8000 on all interfaces for LAN use. Alternatively, install `requirements.txt` in a dedicated Python 3.13 environment and run `uvicorn app.main:app --host 127.0.0.1 --port 8000` from the server directory with both tokens and an absolute persistent `DATABASE_PATH` in the service environment.

Terminate TLS on a reverse proxy with a valid certificate for the dynamic DNS hostname. For a base URL such as `https://tracker.example.org:8443/cattracker`, match only the following methods and paths, remove the prefix, preserve query strings and forward the token headers to the private API.

| Method | External path | Token |
| --- | --- | --- |
| GET | `/cattracker/api/trackers` | Reader |
| GET | `/cattracker/api/locations/history` | Reader |
| POST | `/cattracker/api/locations` | Tracker |

Use independent random tokens. These routes need no IP allowlist. Keep the dashboard, interactive docs and other endpoints private. Avoid logging token headers and redirecting authenticated requests. Verify that missing and wrong-role tokens return 401 and an authenticated reader can load both endpoints from another network.

When moving an existing installation, use SQLite's backup API to take a consistent snapshot, transfer it securely and compare integrity and row counts before switching clients. Keep the original until the new server and clients are verified.

## Presence protocol

Upgrade the backend first. Startup creates a separate latest-presence table. The existing authenticated POST to `/api/locations` accepts a normal location with `gpsFix: true` and `locationAgeMs < 3000`, or a heartbeat containing only `trackerId`, `color` and `gpsFix: false`. Both return 201. Each new report supersedes the last one in server receipt order. An unmarked legacy position clears presence capability for that device. The tracker clock never sets receipt time.

New readers request `GET /api/trackers?includePresence=true` with the reader token. Keep proxy query strings intact. Each row has `serverTime`. Updated trackers include `gpsFix`, `lastSeenAt` and `firstSeenAt`. Position fields (including ID and receipt time) are absent until the first fix and retained unchanged on subsequent heartbeats. The default list, latest location and histories remain position-only. Older servers ignore the query parameter.

Run isolated API tests from this directory with the dependencies in requirements.txt plus httpx installed, using `python -m unittest test_presence`.
