"""Offline regression: no real browser, network, credentials or production writes."""
import contextlib
import importlib.util
import io
import json
import os
import pathlib
import sys
import types
import unittest
from unittest.mock import MagicMock, patch

fake = types.ModuleType("playwright.sync_api")
fake.sync_playwright = MagicMock()
with patch.dict(sys.modules, {"playwright": types.ModuleType("playwright"), "playwright.sync_api": fake}):
    spec = importlib.util.spec_from_file_location("collector", pathlib.Path(__file__).with_name("collect-authorized-browser.py"))
    collector = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(collector)

class CollectorTests(unittest.TestCase):
    def setUp(self):
        self.env = {
            "BETANO_APPROVED_CALENDAR_URL": "https://source.example.invalid/calendar",
            "BETANO_BROWSER_RECEIVER_URL": "https://receiver.example.invalid/v1/browser-ingest",
            "BETANO_BROWSER_TOKEN": "synthetic-qa-token-not-a-real-secret",
            "BETANO_AUTOMATION_APPROVED": "1",
            "BETANO_APPROVED_AUTH_MODE": "none",
        }
        self.engine = MagicMock()
        self.browser = self.engine.chromium.launch.return_value
        self.browser.version = "synthetic-browser-1"
        self.ctx = self.browser.new_context.return_value
        self.page = self.ctx.new_page.return_value
        self.response = self.page.goto.return_value
        self.response.status = 200
        self.response.headers = {"content-type": "application/json", "age": "0", "date": "Tue, 15 Dec 2026 12:00:00 GMT"}
        self.response.body.return_value = b'{"data":{"blocks":[]}}'
        self.client = MagicMock()
        self.client.open.return_value.__enter__.return_value.read.return_value = b'{"status":"ACCEPTED_SHADOW","eventCount":0,"validCount":0}'
        self.stack = contextlib.ExitStack()
        self.addCleanup(self.stack.close)
        self.stack.enter_context(patch.dict(os.environ, self.env, clear=True))
        self.stack.enter_context(patch.object(collector, "scheduled_days", return_value=iter([1797292800000])))
        self.stack.enter_context(patch.dict(sys.modules, {"playwright": types.ModuleType("playwright"), "playwright.sync_api": fake}))
        self.stack.enter_context(patch.object(sys, "argv", ["collector"]))
        self.stack.enter_context(patch.object(fake, "sync_playwright"))
        fake.sync_playwright.return_value.__enter__.return_value = self.engine
        self.stack.enter_context(patch.object(collector.urllib.request, "build_opener", return_value=self.client))
        self.stack.enter_context(contextlib.redirect_stdout(io.StringIO()))

    def test_check_config_no_network(self):
        with patch.object(sys, "argv", ["collector", "--check-config"]), contextlib.redirect_stdout(io.StringIO()) as out:
            collector.main()
        self.assertEqual(json.loads(out.getvalue())["status"], "CONFIG_VALID")
        self.assertFalse(json.loads(out.getvalue())["networkTested"])
        fake.sync_playwright.assert_not_called()
        self.client.open.assert_not_called()

    def test_missing_source(self):
        os.environ.pop("BETANO_APPROVED_CALENDAR_URL")
        with self.assertRaisesRegex(ValueError, "CONFIG_MISSING: BETANO_APPROVED_CALENDAR_URL"):
            collector.main()
        fake.sync_playwright.assert_not_called()

    def test_delivery_envelope(self):
        collector.main()
        req = self.client.open.call_args.args[0]
        body = json.loads(req.data)
        self.assertEqual(body["schema"], "BETANO_BROWSER_CALENDAR_V1")
        self.assertEqual(body["payload"], {"data":{"blocks":[]}})
        self.assertEqual(body["dayMs"], 1797292800000)
        self.assertEqual(body["httpStatus"], 200)
        self.browser.close.assert_called_once()
        self.page.unroute.assert_called_once()

    def test_refused_upstream_stops(self):
        self.response.status = 403
        with self.assertRaisesRegex(RuntimeError, "UPSTREAM_HTTP_403"):
            collector.main()
        self.client.open.assert_not_called()
        self.page.goto.assert_called_once()
        self.browser.close.assert_called_once()

    def test_rate_limit_stops(self):
        self.response.status = 429
        with self.assertRaisesRegex(RuntimeError, "UPSTREAM_HTTP_429"):
            collector.main()
        self.client.open.assert_not_called()

    def test_missing_approval_stops_before_browser(self):
        os.environ.pop("BETANO_AUTOMATION_APPROVED")
        with self.assertRaisesRegex(RuntimeError, "AUTOMATION_NOT_CONFIGURED"):
            collector.main()
        fake.sync_playwright.assert_not_called()

    def test_non_json_stops(self):
        self.response.headers = {"content-type":"text/html"}
        with self.assertRaisesRegex(RuntimeError, "UPSTREAM_NOT_JSON"):
            collector.main()
        self.client.open.assert_not_called()

    def test_rejected_receipt_stops(self):
        self.client.open.return_value.__enter__.return_value.read.return_value = b'{"status":"REJECTED"}'
        with self.assertRaisesRegex(RuntimeError, "RECEIVER_REJECTED"):
            collector.main()
        self.browser.close.assert_called_once()

class CadenceTests(unittest.TestCase):
    def test_three_day_rotation_and_no_catchup(self):
        with patch.object(collector.time,"time",return_value=1797292800), patch.object(collector.time,"monotonic",side_effect=[0,0.2,1,2.4,2.4,2.5,3.4]), patch.object(collector.time,"sleep") as sleep:
            schedule = collector.scheduled_days()
            self.assertEqual([next(schedule) for _ in range(4)], [1797292800000,1797379200000,1797465600000,1797292800000])
            self.assertEqual(sleep.call_count,2)
            self.assertAlmostEqual(sleep.call_args_list[0].args[0],0.8)
            self.assertAlmostEqual(sleep.call_args_list[1].args[0],0.9)
            schedule.close()

if __name__ == "__main__":
    unittest.main()
