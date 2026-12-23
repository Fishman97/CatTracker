import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient

from app import database, main


class PresenceTest(unittest.TestCase):
    def setUp(self):
        directory = self.enterContext(tempfile.TemporaryDirectory())
        self.enterContext(patch.object(database, "DATABASE_PATH", Path(directory) / "test.db"))
        self.enterContext(patch.multiple(main, TRACKER_API_TOKEN="test-write", READER_API_TOKEN="test-read"))
        self.client = self.enterContext(TestClient(main.app))
        self.reader = {"X-Reader-Token": "test-read"}
        self.writer = {"X-Tracker-Token": "test-write"}
        self.heartbeat = dict(trackerId="Milo", color="#aabbcc", gpsFix=False)
        self.position = dict(self.heartbeat, gpsFix=True, latitude=45, longitude=10, locationAgeMs=200, wifiConnected=True)

    def send(self, body, expected=201):
        response = self.client.post("/api/locations", json=body, headers=self.writer)
        self.assertEqual(response.status_code, expected, response.text)
        return response.json()

    def read(self, path="/api/trackers?includePresence=true"):
        response = self.client.get(path, headers=self.reader)
        self.assertEqual(response.status_code, 200)
        return response.json()

    def test_auth_and_validation(self):
        for headers in ({}, self.reader, {"X-Tracker-Token": "test-read"}):
            self.assertEqual(self.client.post("/api/locations", json=self.heartbeat, headers=headers).status_code, 401)
        self.assertEqual(self.client.get("/api/trackers?includePresence=true", headers=self.writer).status_code, 401)
        for body in (dict(self.position, gpsFix=False), dict(self.position, locationAgeMs=3000), dict(self.heartbeat, gpsFix=True), dict(self.heartbeat, latitude=1), dict(self.heartbeat, color="invalid")):
            self.send(body, 422)
        self.assertEqual(self.read(), [])

    def test_startup_loss_restart_and_recovery(self):
        self.send(self.heartbeat)
        first, = self.read()
        self.assertFalse(first["gpsFix"])
        self.assertTrue({"id", "receivedAt", "latitude", "longitude"}.isdisjoint(first))
        self.assertEqual(self.read("/api/trackers"), [])
        self.assertEqual(self.read("/api/trackers/Milo/locations"), [])
        point = self.send(self.position)
        self.assertTrue(self.read()[0]["gpsFix"])
        self.send(self.heartbeat)
        self.send(self.heartbeat)
        database.initialize_database()
        lost, = self.read()
        self.assertFalse(lost["gpsFix"])
        self.assertEqual(lost["firstSeenAt"], first["firstSeenAt"])
        self.assertEqual(lost["receivedAt"], point["receivedAt"])
        self.assertEqual(lost["id"], point["id"])
        self.assertEqual(self.read("/api/trackers"), [point])
        self.assertEqual(self.read("/api/locations/history?from=2000-01-01T00:00:00Z&to=2100-01-01T00:00:00Z"), [point])
        self.send(self.position)
        self.assertTrue(self.read()[0]["gpsFix"])
        self.assertEqual(len(self.read("/api/trackers/Milo/locations")), 2)

    def test_fix_age_boundary_and_large_legacy_age(self):
        self.send(dict(self.position, locationAgeMs=2999))
        self.send(self.heartbeat)
        self.assertFalse(self.read()[0]["gpsFix"])
        self.assertEqual(self.read()[0]["locationAgeMs"], 2999)
        del self.position["gpsFix"]
        self.send(dict(self.position, locationAgeMs=2**32))
        self.assertEqual(self.read()[0]["locationAgeMs"], 2**32)

    def test_legacy_and_rollback(self):
        self.send(self.heartbeat)
        del self.position["gpsFix"]
        point = self.send(self.position)
        self.send(dict(self.heartbeat, trackerId="Nina"))
        self.assertEqual(self.read("/api/trackers"), [point])
        rows = {row["trackerId"]: row for row in self.read()}
        self.assertNotIn("lastSeenAt", rows["Milo"])
        self.assertNotIn("gpsFix", rows["Milo"])
        self.assertFalse(rows["Nina"]["gpsFix"])
