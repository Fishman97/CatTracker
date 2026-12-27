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
    print(f"Positions: {total}")
    print(f"Oldest position: {oldest or '-'}")
    print(f"Latest position: {newest or '-'}")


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
        print("No saved positions.")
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
        connection.execute("DELETE FROM presence WHERE last_seen < ?", (cutoff_text,))
        cursor = connection.execute(
            "DELETE FROM locations WHERE received_at < ?",
            (cutoff_text,),
        )

    print(f"Deleted {cursor.rowcount} positions older than {days} days.")


def main() -> None:
    parser = argparse.ArgumentParser(description="Manage the CatTracker database")
    subparsers = parser.add_subparsers(dest="command", required=True)
    subparsers.add_parser("stats", help="Show database statistics")
    subparsers.add_parser("latest", help="Show the latest position for every tracker")
    purge_parser = subparsers.add_parser("purge", help="Delete old data")
    purge_parser.add_argument("--days", type=int, required=True)
    args = parser.parse_args()

    initialize_database()

    if args.command == "stats":
        show_stats()
    elif args.command == "latest":
        show_latest()
    elif args.command == "purge":
        if args.days < 1:
            parser.error("--days must be at least 1")
        purge(args.days)


if __name__ == "__main__":
    main()
