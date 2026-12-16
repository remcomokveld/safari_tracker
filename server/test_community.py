import json
from pathlib import Path
import tempfile
import threading
import unittest
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from http.server import ThreadingHTTPServer
from community import CATALOG, Store, handler

class CommunityTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.path = str(Path(self.directory.name) / "community.sqlite")
        self.store = Store(self.path)
        self.value = dict(id="00000000-0000-4000-8000-000000000001", speciesId="ZAF-KNP-MAM-077", observedAtMillis=1000, latitude=-24.9, longitude=31.5)

    def tearDown(self):
        self.directory.cleanup()

    def test_catalog_rejects_every_personal_species_even_with_visibility_flag(self):
        animals = json.loads((Path(__file__).parent.parent / "features/safari/src/main/assets/animals.json").read_text())["animals"]
        for animal in animals:
            value = dict(self.value, speciesId=animal["isoId"])
            if animal["isoId"] in CATALOG:
                self.assertIn(self.store.publish(value), (200, 201, 409))
            else:
                with self.assertRaises(ValueError):
                    self.store.publish(value)
        with self.assertRaises(ValueError):
            self.store.publish(dict(self.value, speciesId="ZAF-KNP-MAM-021", public=True))
        self.assertEqual(7, len(CATALOG))

    def test_reopen_retry_conflict_and_incremental_pages(self):
        self.assertEqual(201, self.store.publish(self.value))
        reopened = Store(self.path)
        self.assertEqual(200, reopened.publish(self.value))
        self.assertEqual(409, reopened.publish(dict(self.value, latitude=0)))
        first = reopened.changes(0, 1)
        self.assertEqual(1000, first["items"][0]["observedAtMillis"])
        self.assertGreater(first["items"][0]["receivedAtMillis"], 1000)
        self.assertEqual([], reopened.changes(first["nextCursor"])["items"])
        reopened.publish(dict(self.value, id="00000000-0000-4000-8000-000000000002", observedAtMillis=500))
        second = reopened.changes(first["nextCursor"])
        self.assertEqual(500, second["items"][0]["observedAtMillis"])
        self.assertGreater(second["nextCursor"], first["nextCursor"])

    def test_http_duplicate_and_invalid_species(self):
        server = ThreadingHTTPServer(("127.0.0.1", 0), handler(self.store))
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        base = f"http://127.0.0.1:{server.server_port}/v1/sightings"
        try:
            for status in (201, 200):
                with urlopen(Request(base, data=json.dumps(self.value).encode())) as response:
                    self.assertEqual(status, response.status)
            with self.assertRaises(HTTPError) as error:
                urlopen(Request(base, data=json.dumps(dict(self.value, speciesId="ZAF-KNP-MAM-141")).encode()))
            self.assertEqual(400, error.exception.code)
            error.exception.close()
            with urlopen(base + "?after=0") as response:
                self.assertEqual(1, len(json.load(response)["items"]))
        finally:
            server.shutdown()
            server.server_close()
            thread.join()

if __name__ == "__main__":
    unittest.main()
