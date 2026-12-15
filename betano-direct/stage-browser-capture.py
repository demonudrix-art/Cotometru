"""Offline capture normalization; does not navigate to external URLs.
Usage: python stage-browser-capture.py INPUT.json --received ISO_UTC --output capture-stage.json
"""
import argparse, collections, datetime, hashlib, html, json, os, pathlib, re, time
from playwright.sync_api import sync_playwright

def valid_id(v): return isinstance(v,str) and re.fullmatch(r'[A-Za-z0-9_-]{1,80}',v) is not None
def valid_price(v): return type(v) in (float,int) and 1 < v <= 10000
def suspended(v): return any(v.get(k) is True for k in ('suspended','isSuspended')) or any(v.get(k) is False for k in ('isActive','isAvailable')) or v.get('status')=='SUSPENDED'

def normalize(e):
    if e.get('sportId')!='FOOT' or not valid_id(e.get('id')) or type(e.get('startTime')) is not int: raise ValueError('unsupported event identity')
    parts=e.get('participants',[]); ms=[m for m in e.get('markets',[]) if m.get('type')=='MRES' and m.get('typeId')==1 and m.get('handicap',0)==0]
    m=ms[0] if len(ms)==1 else {}; sel=m.get('selections',[]); n={s.get('name'):s for s in sel}; state='AVAILABLE'
    pair=len(parts)==2 and all(valid_id(x.get('id')) and isinstance(x.get('name'),str) and x['name'].strip() for x in parts) and parts[0]['id']!=parts[1]['id']
    if not ms: state='NO_1X2'
    elif len(ms)!=1 or not valid_id(m.get('id')): state='IDENTITY_REVIEW'
    elif suspended(m): state='SUSPENDED'
    elif not pair or not valid_id(e.get('leagueId')): state='IDENTITY_REVIEW'
    elif len(sel)!=3: state='NO_1X2'
    elif set(n)!=set('1X2') or n['1'].get('teamId')!=parts[0]['id'] or n['2'].get('teamId')!=parts[1]['id'] or [n[k].get('columnIndex') for k in '1X2']!=[0,1,2] or not all(valid_id(s.get('id')) for s in sel) or len({s['id'] for s in sel})!=3: state='IDENTITY_REVIEW'
    elif any(suspended(s) for s in sel): state='SUSPENDED'
    elif not all(valid_price(n[k].get('price')) for k in '1X2'): state='NO_1X2'
    return [e['id'],e['startTime'],m.get('id'),state,*([parts[0]['id'],parts[1]['id'],parts[0]['name'],parts[1]['name']] if pair else [None]*4),*([n[k]['price'] for k in '1X2'] if state=='AVAILABLE' else [None]*3)]

def main():
    a=argparse.ArgumentParser();a.add_argument('input');a.add_argument('--received',required=True);a.add_argument('--output',required=True);args=a.parse_args()
    stamp=datetime.datetime.fromisoformat(args.received.replace('Z','+00:00'))
    if stamp.tzinfo is None: raise ValueError('timezone required')
    b=pathlib.Path(args.input).read_bytes();source=b.decode('utf-8-sig');start=time.monotonic()
    with sync_playwright() as p:
        exe=os.environ.get('CHROMIUM_EXECUTABLE');browser=p.chromium.launch(headless=True,**({'executable_path':exe} if exe else {}))
        try:
            engine=browser.version;ctx=browser.new_context(offline=True,java_script_enabled=False)
            try:
                page=ctx.new_page();page.set_content('<pre id="payload">'+html.escape(source)+'</pre>');payload=json.loads(page.locator('#payload').text_content());assert payload==json.loads(source);assert len(ctx.cookies())==0
            finally:ctx.close()
        finally:browser.close()
    blocks=payload['data']['blocks'];events=[e for block in blocks for e in block['events']];rows=[normalize(e) for e in events];keys={(r[0],r[1]) for r in rows}
    if len(keys)!=len(rows): raise ValueError('duplicate event key; manual review required')
    counts=collections.Counter(r[3] for r in rows);batch={'capture_sha':hashlib.sha256(b).hexdigest(),'source':'OFFLINE_USER_CAPTURE','received_ms':int(stamp.timestamp()*1000),'source_observed_ms':None,'blocks':len(blocks),'events':len(rows),'markets':sum(len(e['markets']) for e in events),'valid':counts['AVAILABLE'],'browser_engine':'Chromium '+engine,'rows':rows}
    pathlib.Path(args.output).write_text(json.dumps(batch,ensure_ascii=False,separators=(',',':')),encoding='utf-8');print(json.dumps({'status':'OK','counts':counts,'events':len(rows),'elapsed_ms':round((time.monotonic()-start)*1000),'capture_sha':batch['capture_sha'],'external_requests':0}))
if __name__=='__main__':main()
