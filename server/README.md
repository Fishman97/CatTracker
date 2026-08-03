# CatTracker server locale

API HTTP leggera basata su FastAPI e SQLite. Il database viene creato
automaticamente in `data/cat_tracker.db` e rimane persistente quando il
container viene ricreato.

## Avvio

```bash
cd server
docker compose up --build -d
```

Verifica:

```bash
curl http://localhost:8000/health
```

Interfaccia web con mappa:

```text
http://192.168.1.100:8000/
```

Documentazione interattiva:

```text
http://localhost:8000/docs
```

## API

La scrittura delle posizioni richiede l'header:

```text
X-Tracker-Token: sostituisci-con-il-token-configurato
```

Le API di lettura sono disponibili sulla rete locale senza token, così la
pagina web può aggiornare la mappa. Prima di pubblicare il server su Internet
sarà necessario proteggere anche queste rotte.

Ultima posizione:

```bash
curl \
  -H 'X-Tracker-Token: sostituisci-con-il-token-configurato' \
  http://localhost:8000/api/trackers/gatto-1/latest
```

Storico, con un massimo configurabile:

```bash
curl \
  -H 'X-Tracker-Token: sostituisci-con-il-token-configurato' \
  'http://localhost:8000/api/trackers/gatto-1/locations?limit=100'
```

## Gestione del database

```bash
docker compose exec api python manage_db.py stats
docker compose exec api python manage_db.py latest
docker compose exec api python manage_db.py purge --days 30
```

Per fermare il server senza cancellare il database:

```bash
docker compose down
```

Non usare `docker compose down -v`: i dati sono comunque in `server/data`, ma
quel comando è facile da confondere con configurazioni che usano volumi Docker.
