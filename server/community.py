"""Local metadata development server. No authentication; bind to loopback only."""
import argparse
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import math
from pathlib import Path
import sqlite3
from urllib.parse import urlparse, parse_qs
from uuid import UUID

# Explicit public catalog, never a client-provided visibility flag.
CATALOG = {
    "ZAF-KNP-MAM-077": "lion", "ZAF-KNP-MAM-070": "leopard",
    "ZAF-KNP-MAM-007": "elephant", "ZAF-KNP-MAM-004": "buffalo",
    "ZAF-KNP-MAM-040": "cheetah", "ZAF-KNP-MAM-011": "African wild dog",
    "ZAF-KNP-MAM-113": "serval",
}

class Store:
    def __init__(self, path):
        self.path = path
        with self.connect() as db:
            db.execute("""CREATE TABLE IF NOT EXISTS sightings (
                sequence INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT UNIQUE NOT NULL,
                species TEXT NOT NULL, observed INTEGER NOT NULL, lat REAL NOT NULL,
                lon REAL NOT NULL, received INTEGER NOT NULL)""")

    def connect(self):
        return sqlite3.connect(self.path, timeout=15)

    def publish(self, value):
        if set(value) != {"id", "speciesId", "observedAtMillis", "latitude", "longitude"}:
            raise ValueError("Unexpected metadata fields")
        if value["speciesId"] not in CATALOG:
            raise ValueError("Species is not public")
        identifier = value["id"]
        if not isinstance(identifier, str) or str(UUID(identifier)) != identifier:
            raise ValueError("id must be a canonical UUID")
        observed = value["observedAtMillis"]
        if type(observed) is not int or not 0 <= observed <= 253402300799999:
            raise ValueError("Invalid observation timestamp")
        for name, limit in (("latitude", 90), ("longitude", 180)):
            number = value[name]
            if type(number) not in (int, float) or not math.isfinite(number) or abs(number) > limit:
                raise ValueError("Invalid coordinates")
        payload = (identifier, value["speciesId"], observed, value["latitude"], value["longitude"])
        with self.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            old = db.execute("SELECT id,species,observed,lat,lon FROM sightings WHERE id=?", (identifier,)).fetchone()
            if old and old != payload:
                return 409
            if not old:
                db.execute("INSERT INTO sightings(id,species,observed,lat,lon,received) VALUES (?,?,?,?,?,?)",
                           (*payload, int(datetime.now(timezone.utc).timestamp()*1000)))
        return 200 if old else 201

    def changes(self, after, limit=100):
        if after < 0 or not 1 <= limit <= 100:
            raise ValueError("Invalid cursor or limit")
        with self.connect() as db:
            rows = db.execute("SELECT sequence,id,species,observed,lat,lon,received FROM sightings WHERE sequence>? ORDER BY sequence LIMIT ?", (after, limit)).fetchall()
        items = [dict(sequence=r[0], id=r[1], speciesId=r[2], observedAtMillis=r[3], latitude=r[4], longitude=r[5], receivedAtMillis=r[6]) for r in rows]
        return dict(items=items, nextCursor=rows[-1][0] if rows else after)


def handler(store):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass  # Do not log sighting payloads or locations.

        def respond(self, status, body):
            data = json.dumps(body, allow_nan=False).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_POST(self):
            if self.path != "/v1/sightings":
                return self.respond(404, {})
            try:
                size = int(self.headers.get("Content-Length", "0"))
                if not 0 < size <= 4096:
                    raise ValueError("Invalid body length")
                value = json.loads(self.rfile.read(size))
                if not isinstance(value, dict):
                    raise ValueError("Expected object")
                self.respond(store.publish(value), {})
            except (ValueError, TypeError, KeyError):
                self.respond(400, {"error": "Invalid public sighting metadata"})

        def do_GET(self):
            parsed = urlparse(self.path)
            if parsed.path != "/v1/sightings":
                return self.respond(404, {})
            try:
                params = parse_qs(parsed.query)
                self.respond(200, store.changes(int(params.get("after", ["0"])[0]), int(params.get("limit", ["100"])[0])))
            except ValueError:
                self.respond(400, {"error": "Invalid cursor or limit"})
    return Handler

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--database", default="community.sqlite")
    parser.add_argument("--port", type=int, default=8787)
    args = parser.parse_args()
    ThreadingHTTPServer(("127.0.0.1", args.port), handler(Store(args.database))).serve_forever()
