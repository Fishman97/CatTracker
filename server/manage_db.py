import argparse
from datetime import UTC, datetime, timedelta

from app.database import DATABASE_PATH, database, initialize_database


def show_stats() -> None:
    with database() as connection:
        total = connection.execute("SELECT COUNT(*) FROM locations").fetchone()[0]
        trackers = connection.execute(
            "SELECT COUNT(DISTINCT tracker_id) FROM locations"
        ).fetchone()[0]
        oldest, newest = connection.execute(
            "SELECT MIN(received_at), MAX(received_at) FROM locations"
        ).fetchone()

    print(f"Database: {DATABASE_PATH}")
    print(f"Tracker: {trackers}")
    print(f"Posizioni: {total}")
    print(f"Prima posizione: {oldest or '-'}")
    print(f"Ultima posizione: {newest or '-'}")


def show_latest() -> None:
    with database() as connection:
        rows = connection.execute(
            """
            SELECT tracker_id, latitude, longitude, received_at
            FROM locations
            WHERE id IN (
                SELECT MAX(id) FROM locations GROUP BY tracker_id
            )
            ORDER BY tracker_id
            """
        ).fetchall()

    if not rows:
        print("Nessuna posizione salvata.")
        return

    for row in rows:
        print(
            f"{row['tracker_id']}: "
            f"{row['latitude']:.6f}, {row['longitude']:.6f} "
            f"({row['received_at']})"
        )


def purge(days: int) -> None:
    cutoff = datetime.now(UTC) - timedelta(days=days)
    cutoff_text = cutoff.isoformat().replace("+00:00", "Z")

    with database() as connection:
        cursor = connection.execute(
            "DELETE FROM locations WHERE received_at < ?",
            (cutoff_text,),
        )

    print(f"Eliminate {cursor.rowcount} posizioni più vecchie di {days} giorni.")


def main() -> None:
    parser = argparse.ArgumentParser(description="Gestione database CatTracker")
    subparsers = parser.add_subparsers(dest="command", required=True)
    subparsers.add_parser("stats", help="Mostra statistiche del database")
    subparsers.add_parser("latest", help="Mostra l'ultima posizione di ogni tracker")
    purge_parser = subparsers.add_parser("purge", help="Elimina dati vecchi")
    purge_parser.add_argument("--days", type=int, required=True)
    args = parser.parse_args()

    initialize_database()

    if args.command == "stats":
        show_stats()
    elif args.command == "latest":
        show_latest()
    elif args.command == "purge":
        if args.days < 1:
            parser.error("--days deve essere almeno 1")
        purge(args.days)


if __name__ == "__main__":
    main()
