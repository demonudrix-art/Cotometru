import argparse
import json
import os
import time
import uuid
import urllib.request
import urllib.parse

DAY = 86400000
POLL_INTERVAL = 1.0
TIMEOUT = 20000
MAX_RESPONSE_BYTES = 3500000


def https_url(name):
    url = os.environ.get(name)
    if not url:
        raise ValueError(f"CONFIG_MISSING: {name}")
    parsed = urllib.parse.urlsplit(url)

    if (
        parsed.scheme != "https"
        or not parsed.hostname
        or parsed.username
        or parsed.password
        or parsed.query
        or parsed.fragment
    ):
        raise ValueError(f"{name}: invalid URL")

    return url


class NoRedirect(urllib.request.HTTPRedirectHandler):

    def redirect_request(self, *args, **kwargs):
        return None


def scheduled_days():
    index = 0

    while True:
        started = time.monotonic()
        today = int(time.time() * 1000) // DAY * DAY

        yield today + (index % 3) * DAY

        index += 1

        elapsed = time.monotonic() - started
        remaining = POLL_INTERVAL - elapsed

        if remaining > 0:
            time.sleep(remaining)


def read_config():
    if os.environ.get("BETANO_AUTOMATION_APPROVED") != "1":
        raise RuntimeError("AUTOMATION_NOT_CONFIGURED: set BETANO_AUTOMATION_APPROVED=1 in the authorized runtime")

    source = https_url("BETANO_APPROVED_CALENDAR_URL")
    sink = https_url("BETANO_BROWSER_RECEIVER_URL")
    token = os.environ.get("BETANO_BROWSER_TOKEN", "")

    if len(token) < 32:
        raise ValueError("RECEIVER_TOKEN_INVALID")

    mode = os.environ.get("BETANO_APPROVED_AUTH_MODE", "")
    headers = {"Accept": "application/json"}

    if mode == "authorization":
        credential = os.environ.get("BETANO_APPROVED_CREDENTIAL", "")
        if not credential.strip():
            raise ValueError("CONFIG_MISSING: BETANO_APPROVED_CREDENTIAL")
        headers["Authorization"] = credential
    elif mode != "none":
        raise ValueError("INVALID_AUTH_MODE")

    if urllib.parse.urlsplit(sink).path != "/v1/browser-ingest":
        raise ValueError("INVALID_RECEIVER_PATH")

    if urllib.parse.urlsplit(source).hostname == urllib.parse.urlsplit(sink).hostname:
        raise ValueError("INVALID_RECEIVER_HOST")

    return source, sink, token, headers


def main():
    parser = argparse.ArgumentParser(description="Authorized browser collector")
    parser.add_argument("--check-config", action="store_true", help="Validate configuration without network requests")
    args = parser.parse_args()
    source, sink, token, headers = read_config()
    if args.check_config:
        print(json.dumps({"status": "CONFIG_VALID", "networkTested": False, "intervalMs": 1000}))
        return

    from playwright.sync_api import sync_playwright
    client = urllib.request.build_opener(NoRedirect())

    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)

        try:
            context = browser.new_context()

            try:
                page = context.new_page()

                print(json.dumps({
                    "status": "COLLECTOR_STARTED",
                    "intervalMs": 1000,
                    "browser": browser.version
                }), flush=True)

                for day in scheduled_days():
                    started = time.monotonic()

                    url = source + "?" + urllib.parse.urlencode({
                        "timeZoneId": "UTC",
                        "day": day,
                        "sort": "Leagues"
                    })

                    def route_handler(route):
                        if route.request.url == url:
                            route.continue_(headers={
                                **route.request.headers,
                                **headers
                            })
                        else:
                            route.abort()

                    page.route("**/*", route_handler)

                    try:
                        response = page.goto(
                            url,
                            wait_until="domcontentloaded",
                            timeout=TIMEOUT
                        )

                        received = int(time.time() * 1000)

                        if response is None:
                            raise RuntimeError("NO_HTTP_RESPONSE")

                        if response.status != 200:
                            raise RuntimeError(
                                f"UPSTREAM_HTTP_{response.status}"
                            )

                        rh = response.headers

                        if "json" not in rh.get(
                            "content-type", ""
                        ).lower():
                            raise RuntimeError("UPSTREAM_NOT_JSON")

                        raw = response.body()

                        if len(raw) > MAX_RESPONSE_BYTES:
                            raise RuntimeError("UPSTREAM_TOO_LARGE")

                        payload = json.loads(raw)

                        blocks = payload.get(
                            "data", {}
                        ).get("blocks")

                        if not isinstance(blocks, list):
                            raise RuntimeError("UPSTREAM_SCHEMA")

                        envelope = {
                            "schema": "BETANO_BROWSER_CALENDAR_V1",
                            "collectorId": "betano-playwright-v1",
                            "captureId": str(uuid.uuid4()),
                            "dayMs": day,
                            "receivedMs": received,
                            "httpStatus": 200,
                            "headers": {
                                key: rh[key]
                                for key in (
                                    "age",
                                    "date",
                                    "content-type"
                                )
                                if key in rh
                            },
                            "payload": payload
                        }

                        request = urllib.request.Request(
                            sink,
                            data=json.dumps(
                                envelope,
                                separators=(",", ":")
                            ).encode(),
                            headers={
                                "Content-Type": "application/json",
                                "Authorization": "Bearer " + token
                            },
                            method="POST"
                        )

                        with client.open(
                            request, timeout=20
                        ) as result:
                            ack = json.loads(result.read(4096))

                        if ack.get("status") not in (
                            "ACCEPTED_SHADOW",
                            "DUPLICATE"
                        ):
                            raise RuntimeError("RECEIVER_REJECTED")

                        elapsed = round(
                            (time.monotonic() - started) * 1000
                        )

                        print(json.dumps({
                            "status": ack["status"],
                            "dayMs": day,
                            "eventCount": ack.get("eventCount"),
                            "validCount": ack.get("validCount"),
                            "unchangedSnapshot": ack.get(
                                "unchangedSnapshot"
                            ),
                            "cacheAgeSec": ack.get("cacheAgeSec"),
                            "elapsedMs": elapsed
                        }), flush=True)

                    finally:
                        page.unroute("**/*", route_handler)

            finally:
                context.close()

        finally:
            browser.close()


if __name__ == "__main__":
    try:
        main()

    except KeyboardInterrupt:
        print("COLLECTOR_STOPPED", flush=True)

    except Exception as exc:
        print(json.dumps({
            "status": "COLLECTOR_FAILED",
            "errorType": type(exc).__name__,
            "configError": str(exc) if str(exc).startswith(("CONFIG_MISSING:", "AUTOMATION_NOT_CONFIGURED", "RECEIVER_TOKEN_INVALID", "INVALID_AUTH_MODE", "INVALID_RECEIVER_PATH", "INVALID_RECEIVER_HOST")) else None
        }), flush=True)
        raise
