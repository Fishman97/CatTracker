import os
import secrets
from contextlib import asynccontextmanager
from datetime import UTC, datetime
from typing import Annotated

from fastapi import Depends, FastAPI, Header, HTTPException, Query, status
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, ConfigDict, Field

from .database import database, initialize_database


TRACKER_API_TOKEN = os.getenv("TRACKER_API_TOKEN", "")
READER_API_TOKEN = os.getenv("READER_API_TOKEN", "")


class LocationInput(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    tracker_id: str = Field(alias="trackerId", min_length=1, max_length=64)
    color: str = Field(default="#1E7457", pattern=r"^#[0-9A-Fa-f]{6}$")
    timestamp: datetime | None = None
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    altitude_meters: float | None = Field(default=None, alias="altitudeMeters")
    speed_kmh: float | None = Field(default=None, alias="speedKmh", ge=0)
    course_degrees: float | None = Field(
        default=None,
        alias="courseDegrees",
        ge=0,
        le=360,
    )
    satellites: int | None = Field(default=None, ge=0)
    hdop: float | None = Field(default=None, ge=0)
    location_age_ms: int = Field(alias="locationAgeMs", ge=0)
    wifi_connected: bool = Field(alias="wifiConnected")
    wifi_rssi: int | None = Field(default=None, alias="wifiRssi")


def require_write_token(
    x_tracker_token: Annotated[str | None, Header()] = None,
) -> None:
    if not TRACKER_API_TOKEN:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="TRACKER_API_TOKEN is not configured on the server",
        )

    if not x_tracker_token or not secrets.compare_digest(
        x_tracker_token,
        TRACKER_API_TOKEN,
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid tracker write token",
        )


def require_read_token(
    x_reader_token: Annotated[str | None, Header()] = None,
) -> None:
    if not READER_API_TOKEN:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="READER_API_TOKEN is not configured on the server",
        )

    if not x_reader_token or not secrets.compare_digest(
        x_reader_token,
        READER_API_TOKEN,
    ):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid reader token",
        )


def serialize_location(row: dict) -> dict:
    return {
        "id": row["id"],
        "trackerId": row["tracker_id"],
        "color": row["color"],
        "timestamp": row["gps_timestamp"],
        "latitude": row["latitude"],
        "longitude": row["longitude"],
        "altitudeMeters": row["altitude_meters"],
        "speedKmh": row["speed_kmh"],
        "courseDegrees": row["course_degrees"],
        "satellites": row["satellites"],
        "hdop": row["hdop"],
        "locationAgeMs": row["location_age_ms"],
        "wifiConnected": bool(row["wifi_connected"]),
        "wifiRssi": row["wifi_rssi"],
        "receivedAt": row["received_at"],
    }


@asynccontextmanager
async def lifespan(_: FastAPI):
    initialize_database()
    yield


app = FastAPI(
    title="CatTracker API",
    version="1.2.0",
    lifespan=lifespan,
)
app.mount("/static", StaticFiles(directory="static"), name="static")


@app.get("/", include_in_schema=False)
def dashboard() -> FileResponse:
    return FileResponse("static/index.html")


@app.get("/health")
def health() -> dict:
    with database() as connection:
        connection.execute("SELECT 1").fetchone()
    return {"status": "ok"}


@app.post(
    "/api/locations",
    status_code=status.HTTP_201_CREATED,
    dependencies=[Depends(require_write_token)],
)
def create_location(location: LocationInput) -> dict:
    gps_timestamp = location.timestamp.isoformat().replace("+00:00", "Z") if location.timestamp else None

    with database() as connection:
        cursor = connection.execute(
            """
            INSERT INTO locations (
                tracker_id,
                color,
                gps_timestamp,
                latitude,
                longitude,
                altitude_meters,
                speed_kmh,
                course_degrees,
                satellites,
                hdop,
                location_age_ms,
                wifi_connected,
                wifi_rssi
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                location.tracker_id,
                location.color.upper(),
                gps_timestamp,
                location.latitude,
                location.longitude,
                location.altitude_meters,
                location.speed_kmh,
                location.course_degrees,
                location.satellites,
                location.hdop,
                location.location_age_ms,
                int(location.wifi_connected),
                location.wifi_rssi,
            ),
        )
        row = connection.execute(
            "SELECT * FROM locations WHERE id = ?",
            (cursor.lastrowid,),
        ).fetchone()

    return serialize_location(dict(row))


@app.get(
    "/api/trackers",
    dependencies=[Depends(require_read_token)],
)
def list_trackers() -> list[dict]:
    with database() as connection:
        rows = connection.execute(
            """
            SELECT location.*
            FROM locations AS location
            INNER JOIN (
                SELECT tracker_id, MAX(id) AS latest_id
                FROM locations
                GROUP BY tracker_id
            ) AS latest ON latest.latest_id = location.id
            ORDER BY location.tracker_id
            """
        ).fetchall()

    return [serialize_location(dict(row)) for row in rows]


def utc_database_timestamp(value: datetime) -> str:
    if value.tzinfo is None:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="History timestamps must include a timezone",
        )
    return (
        value.astimezone(UTC)
        .isoformat(timespec="milliseconds")
        .replace("+00:00", "Z")
    )


@app.get(
    "/api/locations/history",
    dependencies=[Depends(require_read_token)],
)
def daily_location_history(
    from_time: Annotated[datetime, Query(alias="from")],
    to_time: Annotated[datetime, Query(alias="to")],
    limit: Annotated[int, Query(ge=1, le=100_000)] = 100_000,
) -> list[dict]:
    from_timestamp = utc_database_timestamp(from_time)
    to_timestamp = utc_database_timestamp(to_time)
    if to_timestamp <= from_timestamp:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="History end time must be after start time",
        )

    with database() as connection:
        rows = connection.execute(
            """
            SELECT * FROM (
                SELECT * FROM locations
                WHERE received_at >= ? AND received_at < ?
                ORDER BY id DESC
                LIMIT ?
            ) AS recent_locations
            ORDER BY id ASC
            """,
            (from_timestamp, to_timestamp, limit),
        ).fetchall()

    return [serialize_location(dict(row)) for row in rows]


@app.get(
    "/api/trackers/{tracker_id}/latest",
    dependencies=[Depends(require_read_token)],
)
def latest_location(tracker_id: str) -> dict:
    with database() as connection:
        row = connection.execute(
            """
            SELECT * FROM locations
            WHERE tracker_id = ?
            ORDER BY id DESC
            LIMIT 1
            """,
            (tracker_id,),
        ).fetchone()

    if row is None:
        raise HTTPException(status_code=404, detail="Tracker not found")

    return serialize_location(dict(row))


@app.get(
    "/api/trackers/{tracker_id}/locations",
    dependencies=[Depends(require_read_token)],
)
def location_history(
    tracker_id: str,
    limit: Annotated[int, Query(ge=1, le=1000)] = 100,
) -> list[dict]:
    with database() as connection:
        rows = connection.execute(
            """
            SELECT * FROM locations
            WHERE tracker_id = ?
            ORDER BY id DESC
            LIMIT ?
            """,
            (tracker_id, limit),
        ).fetchall()

    return [serialize_location(dict(row)) for row in reversed(rows)]
