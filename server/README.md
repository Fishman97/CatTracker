# CatTracker local server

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

Every `/api/trackers` read endpoint requires the separate reader header:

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
