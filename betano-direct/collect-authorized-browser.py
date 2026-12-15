"""One collection cycle in a provider-approved Playwright environment.
Requires explicit approved calendar URL and receiver credentials. No cookies,
proxy changes, challenge handling, or retry on access rejection.
"""
import json, os, time, uuid, urllib.request, urllib.parse
from playwright.sync_api import sync_playwright
DAY=86400000
def https_url(name):
    u=os.environ[name]; p=urllib.parse.urlsplit(u)
    if p.scheme!="https" or not p.hostname or p.username or p.password or p.query or p.fragment:
        raise ValueError(name+": expected HTTPS URL without credentials or query")
    return u
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs): return None
def main():
    source=https_url("BETANO_APPROVED_CALENDAR_URL")
    sink=https_url("BETANO_BROWSER_RECEIVER_URL")
    token=os.environ["BETANO_BROWSER_TOKEN"]
    if len(token)<32: raise ValueError("receiver token missing")
    if os.environ.get("BETANO_AUTOMATION_APPROVED")!="1":
        raise RuntimeError("AUTOMATION_NOT_CONFIGURED")
    mode=os.environ["BETANO_APPROVED_AUTH_MODE"]
    headers={"Accept":"application/json"}
    if mode=="authorization":
        headers["Authorization"]=os.environ["BETANO_APPROVED_CREDENTIAL"]
    elif mode!="none": raise ValueError("unsupported provider authentication mode")
    if urllib.parse.urlsplit(sink).path!="/v1/browser-ingest": raise ValueError("invalid receiver path")
    if urllib.parse.urlsplit(source).hostname==urllib.parse.urlsplit(sink).hostname: raise ValueError("source and receiver must differ")
    client=urllib.request.build_opener(NoRedirect())
    today=int(time.time()*1000)//DAY*DAY
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        try:
            ctx=browser.new_context()
            try:
                page=ctx.new_page()
                for day in (today,today+DAY,today+2*DAY):
                    url=source+"?"+urllib.parse.urlencode({"timeZoneId":"UTC","day":day,"sort":"Leagues"})
                    # Scope any provider-issued authorization to the exact approved host/path.
                    def route(r):
                        if r.request.url==url: r.continue_(headers={**r.request.headers,**headers})
                        else: r.abort()
                    page.route("**/*",route)
                    try:
                        response=page.goto(url,wait_until="domcontentloaded",timeout=20000)
                        stamp=int(time.time()*1000)
                        if response is None: raise RuntimeError("NO_HTTP_RESPONSE")
                        if response.status!=200: raise RuntimeError("UPSTREAM_HTTP_"+str(response.status))
                        rh=response.headers
                        if "json" not in rh.get("content-type","").lower(): raise RuntimeError("UPSTREAM_NOT_JSON")
                        raw=response.body()
                        if len(raw)>3500000: raise RuntimeError("UPSTREAM_TOO_LARGE")
                        payload=json.loads(raw)
                        if not isinstance(payload.get("data",{}).get("blocks"),list): raise RuntimeError("UPSTREAM_SCHEMA")
                        envelope={"schema":"BETANO_BROWSER_CALENDAR_V1","collectorId":"betano-playwright-v1","captureId":str(uuid.uuid4()),"dayMs":day,"receivedMs":stamp,"httpStatus":200,"headers":{k:rh[k] for k in ("age","date","content-type") if k in rh},"payload":payload}
                        req=urllib.request.Request(sink,data=json.dumps(envelope,separators=(",",":")).encode(),headers={"Content-Type":"application/json","Authorization":"Bearer "+token},method="POST")
                        with client.open(req,timeout=20) as res:
                            ack=json.loads(res.read(4096))
                        if ack.get("status") not in ("ACCEPTED_SHADOW","DUPLICATE"): raise RuntimeError("RECEIVER_REJECTED")
                        print(json.dumps({"dayMs":day,"status":ack["status"],"eventCount":ack.get("eventCount"),"validCount":ack.get("validCount")}))
                    finally: page.unroute("**/*",route)
            finally: ctx.close()
        finally: browser.close()
if __name__=="__main__":main()
