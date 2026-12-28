"""Live TCP integration tests for the JCacheDB Python SDK."""

import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(__file__))
from jcachedb import JCacheClient


class TestJCacheClientLive(unittest.TestCase):
    PORT = int(os.environ.get("JCACHEDB_TEST_PORT", "17379"))

    def test_crud_ttl_and_injection_guard(self) -> None:
        with JCacheClient("127.0.0.1", self.PORT) as client:
            self.assertEqual(client.ping(), "PONG")
            self.assertEqual(client.set("py_name", "Krishna"), "OK")
            self.assertEqual(client.get("py_name"), "Krishna")
            self.assertEqual(client.set_ex("py_otp", 60, "458921"), "OK")
            self.assertEqual(client.get("py_otp"), "458921")
            self.assertEqual(client.increment("py_counter"), 1)
            self.assertEqual(client.increment("py_counter"), 2)
            self.assertTrue(client.delete("py_name"))
            self.assertIsNone(client.get("py_name"))
            self.assertGreaterEqual(client.db_size(), 2)

            with self.assertRaises(ValueError):
                client.set("bad", "v\r\nFLUSHDB")
            with self.assertRaises(ValueError):
                client.execute("PING\nFLUSHALL")


if __name__ == "__main__":
    unittest.main()
