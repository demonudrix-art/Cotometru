"""Offline browser regression. No external navigation, credentials, or database writes.

Install Playwright 1.57.0 and its supported Chromium in a dedicated environment.
Run: python browser-selftest.py [local_calendar_json]
Optional CHROMIUM_EXECUTABLE selects an installed Chromium.
"""
import html
import json
import os
import pathlib
import sys
import time
from playwright.sync_api import sync_playwright

def run():
    source = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8-sig") if len(sys.argv) > 1 else json.dumps(
        {"data": {"blocks": [{"events": [{"id": "synthetic-1", "markets": [{"type": "MRES", "typeId": 1,
        "selections": [{"name": "1", "price": 2.1}, {"name": "X", "price": 3.2}, {"name": "2", "price": 3.4}]}]}]}]}}
    )
    started = time.monotonic()
    with sync_playwright() as p:
        executable = os.environ.get("CHROMIUM_EXECUTABLE")
        browser = p.chromium.launch(headless=True, **({"executable_path": executable} if executable else {}))
        try:
            ctx = browser.new_context(offline=True, java_script_enabled=False)
            try:
                page = ctx.new_page()
                page.set_content("<html><body><pre id='payload'>" + html.escape(source) + "</pre></body></html>")
                payload = json.loads(page.locator("#payload").text_content())
                assert payload == json.loads(source), "JSON_ROUNDTRIP_MISMATCH"
                blocks = payload["data"]["blocks"]
                assert isinstance(blocks, list), "INVALID_BLOCKS"
                events = [event for block in blocks for event in block["events"]]
                print(json.dumps({"status": "OK", "mode": "OFFLINE_SELFTEST", "chromium": browser.version,
                    "blocks": len(blocks), "events": len(events), "cookies": len(ctx.cookies()),
                    "external_navigation": False, "elapsed_ms": round((time.monotonic() - started)*1000)}))
            finally:
                ctx.close()
        finally:
            browser.close()

if __name__ == "__main__":
    run()
