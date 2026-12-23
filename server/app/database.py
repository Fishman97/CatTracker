import os
import sqlite3
from contextlib import contextmanager
from pathlib import Path
from typing import Iterator


DATABASE_PATH = Path(os.getenv("DATABASE_PATH", "/data/cat_tracker.db"))


def connect() -> sqlite3.Connection:
    DATABASE_PATH.parent.mkdir(parents=True, exist_ok=True)
    connection = sqlite3.connect(DATABASE_PATH, timeout=10)
    connection.row_factory = sqlite3.Row
    connection.execute("PRAGMA foreign_keys = ON")
    connection.execute("PRAGMA busy_timeout = 5000")
    return connection


@contextmanager
def database() -> Iterator[sqlite3.Connection]:
    connection = connect()
    try:
        yield connection
        connection.commit()
    except Exception:
        connection.rollback()
        raise
    finally:
        connection.close()


def initialize_database() -> None:
    with database() as connection:
        connection.execute("PRAGMA journal_mode = WAL")
        connection.execute("PRAGMA synchronous = NORMAL")
        connection.executescript(
            """
            CREATE TABLE IF NOT EXISTS presence (
                tracker_id TEXT PRIMARY KEY,
                color TEXT NOT NULL,
                has_fix INTEGER NOT NULL,
                first_seen TEXT NOT NULL,
                last_seen TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS locations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tracker_id TEXT NOT NULL,
                color TEXT NOT NULL DEFAULT '#1E7457',
                gps_timestamp TEXT,
                latitude REAL NOT NULL CHECK(latitude BETWEEN -90 AND 90),
                longitude REAL NOT NULL CHECK(longitude BETWEEN -180 AND 180),
                altitude_meters REAL,
                speed_kmh REAL,
                course_degrees REAL,
                satellites INTEGER,
                hdop REAL,
                location_age_ms INTEGER NOT NULL,
                wifi_connected INTEGER NOT NULL,
                wifi_rssi INTEGER,
                received_at TEXT NOT NULL DEFAULT (
                    strftime('%Y-%m-%dT%H:%M:%fZ', 'now')
                )
            );

            CREATE INDEX IF NOT EXISTS idx_locations_tracker_received
                ON locations (tracker_id, received_at DESC);

            CREATE INDEX IF NOT EXISTS idx_locations_received
                ON locations (received_at DESC);
            """
        )

        columns = {
            row["name"]
            for row in connection.execute("PRAGMA table_info(locations)").fetchall()
        }
        if "color" not in columns:
            connection.execute(
                "ALTER TABLE locations "
                "ADD COLUMN color TEXT NOT NULL DEFAULT '#1E7457'"
            )

        connection.execute("PRAGMA optimize")
