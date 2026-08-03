# CatTracker local server

Lightweight HTTP API built with FastAPI and SQLite. The database is created
automatically at `data/cat_tracker.db` and remains persistent when the
container is rebuilt.

## Start

Create the local environment file and choose a long random token:

```bash
cp .env.example .env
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

Read endpoints are available without a token on the local network so the web
dashboard and Android app can refresh the map. Protect these endpoints before
exposing the server to the Internet.

Latest position:

```bash
curl http://localhost:8000/api/trackers/tracker-1/latest
```

Position history with a configurable maximum result count:

```bash
curl 'http://localhost:8000/api/trackers/tracker-1/locations?limit=100'
```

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
