"""Read-only, account-restricted feed behind Tailscale Serve."""
import datetime as dt
import time
from collections import Counter
from functools import lru_cache
from statistics import median
import hashlib
import hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sqlite3
import re
from urllib.parse import urlsplit
from credits import CreditCache, tightest
from agent import timeline

ROOT = Path(__file__).resolve().parent
DATA = Path.home() / ".t3" / "userdata"
APK = "T3-Widgets.apk"
PORT = 17453
CREDITS = CreditCache()

# The active run takes precedence over a queued follow-up. The default
# feed excludes messages. Only a pinned Agent widget requests a timeline.
THREADS = """
SELECT t.thread_id id, substr(t.title,1,96) title, substr(p.title,1,44) project,
       t.updated_at changed, q.kind request, q.created_at waiting,
       r.status state, r.run_id, COALESCE(json_extract(r.payload_json,'$.startedAt'),r.requested_at) started,
       r.completed_at ended, julianday(r.completed_at) end_order,
       substr(json_extract(r.payload_json,'$.modelSelection.model'),1,64) model
FROM orchestration_v2_projection_threads t JOIN projection_projects p USING(project_id)
LEFT JOIN orchestration_v2_projection_runtime_requests q ON q.rowid=(
  SELECT rq.rowid FROM orchestration_v2_projection_runtime_requests rq
  WHERE rq.thread_id=t.thread_id AND rq.status='pending' AND rq.kind!='auth_refresh'
  ORDER BY (rq.kind='user_input'), rq.created_at DESC LIMIT 1)
LEFT JOIN orchestration_v2_projection_runs r ON r.run_id=(
  SELECT rr.run_id FROM orchestration_v2_projection_runs rr
  WHERE rr.thread_id=t.thread_id AND rr.status!='rolled_back'
  ORDER BY (rr.status IN ('running','preparing','starting','waiting')) DESC, rr.ordinal DESC LIMIT 1)
WHERE t.deleted_at IS NULL AND t.archived_at IS NULL
  AND p.deleted_at IS NULL AND p.archived_at IS NULL
  AND json_extract(t.payload_json,'$.lineage.relationshipToParent') IS NOT 'subagent'
  AND COALESCE(json_extract(t.payload_json,'$.lineage.sideChat'),0)=0
ORDER BY t.updated_at DESC, t.thread_id
"""
# Some user-only prompts have a waiting card but no runtime request. Check
# only their status and timing, never the prompt, response or link itself.
WAITING_CARD = """
SELECT updated_at FROM orchestration_v2_projection_turn_items i
WHERE i.thread_id=? AND i.type='secret_request' AND i.status='waiting' AND i.run_id=?
UNION ALL
SELECT updated_at FROM orchestration_v2_projection_turn_items i
WHERE i.thread_id=? AND i.type='link_request' AND i.status='waiting'
  AND NOT EXISTS (
    SELECT 1 FROM orchestration_v2_projection_messages m
    WHERE m.thread_id=i.thread_id AND m.role='user'
      AND m.updated_at>COALESCE(json_extract(i.payload_json,'$.startedAt'),i.updated_at)
      AND json_extract(m.payload_json,'$.createdBy')='user')
LIMIT 1
"""
HISTORY = """
SELECT date(r.completed_at,'localtime') day, r.status,
       substr(json_extract(r.payload_json,'$.modelSelection.model'),1,64) model,
       (julianday(r.completed_at)-julianday(coalesce(json_extract(r.payload_json,'$.startedAt'),r.requested_at)))*86400 duration
FROM orchestration_v2_projection_runs r
JOIN orchestration_v2_projection_threads t USING(thread_id)
JOIN projection_projects p USING(project_id)
WHERE r.status IN ('completed','failed') AND r.completed_at>=?
  AND t.deleted_at IS NULL AND p.deleted_at IS NULL
  AND json_extract(t.payload_json,'$.lineage.relationshipToParent') IS NOT 'subagent'
  AND COALESCE(json_extract(t.payload_json,'$.lineage.sideChat'),0)=0
"""
TOOLS = """
SELECT type, status, count(*) n FROM orchestration_v2_projection_turn_items
WHERE run_id=? AND type IN ('command_execution','dynamic_tool','file_change','web_search','subagent')
GROUP BY type,status
"""
PHASES={'command_execution':'Terminal','dynamic_tool':'Using tools','file_change':'Editing',
        'web_search':'Searching','subagent':'Delegating'}

def recent_state(db,item):
    if item['request']:
        return 'Question' if item['request']=='user_input' else 'Approval'
    active=item['state'] in ('preparing','starting','running','waiting')
    tid=item['id']
    # Finished and the legacy summaries skip reverted runs. Recents can
    # show a rollback, but an active run still outranks a queued follow-up.
    if not active:
        latest=db.execute("""SELECT status FROM orchestration_v2_projection_runs
                             WHERE thread_id=? ORDER BY ordinal DESC LIMIT 1""",(tid,)).fetchone()
        if latest and latest['status']=='rolled_back':
            return 'Rolled back'
    return (item['state'] or 'idle').capitalize()

def activity(db, run):
    count=0
    phase=''
    for row in db.execute(TOOLS,(run,)):
        count+=row['n']
        if row['status'] in ('pending','running','waiting'):
            phase=PHASES[row['type']]
    return {'tools':count,'phase':phase}

def history(db,today):
    days=[today-dt.timedelta(days=i) for i in range(13,-1,-1)]
    start=dt.datetime.combine(days[0],dt.time()).astimezone(dt.timezone.utc)
    totals=Counter()
    models=Counter()
    failed=0
    durations=[]
    for row in db.execute(HISTORY,(start.strftime('%Y-%m-%dT%H:%M:%S.000Z'),)):
        if row['status']=='failed':
            failed+=int(row['day']==today.isoformat())
            continue
        totals[row['day']]+=1
        if row['day']>=days[7].isoformat():
            models[row['model'] or 'Default']+=1
            if row['duration'] is not None and row['duration']>=0:
                durations.append(row['duration'])
    values=[totals[d.isoformat()] for d in days]
    return {'week':values[7:],'weekday':today.weekday(),'previous':sum(values[:7]),
            'failedToday':failed,'medianSeconds':round(median(durations)) if durations else None,
            'models':[{'model':model,'runs':runs} for model,runs in models.most_common(4)]}

def snapshot(data=DATA, include_agent=False):
    db=sqlite3.connect((data/'statev2.sqlite').as_uri()+'?mode=ro',uri=True,timeout=1)
    try:
        db.row_factory=sqlite3.Row
        db.execute('PRAGMA query_only=ON')
        db.execute('BEGIN')
        stats=history(db,dt.date.today())
        groups={'running':[],'inbox':[],'recent':[],'recentThreads':[]}
        counts=Counter({k:0 for k in groups})
        finished=[]
        focus=None
        if include_agent:
            cutoff=db.execute("SELECT julianday('now','-15 minutes')").fetchone()[0]
        for row in db.execute(THREADS):
            item=dict(row)
            # A waiting card can be the only signal of a question, including
            # on a thread outside the eight visible recents. Count it once.
            if not item['request']:
                active=item['state'] in ('preparing','starting','running','waiting')
                pending=db.execute(WAITING_CARD,(item['id'],item['run_id'] if active else None,item['id'])).fetchone()
                if pending:
                    item.update(request='user_input',waiting=pending[0])
            if include_agent and row['run_id']:
                # THREADS is ordered by the latest activity within each priority.
                active=row['state'] in ('running','starting','preparing','waiting','queued')
                if active or (row['end_order'] and row['end_order']>=cutoff):
                    state=recent_state(db,item)
                    priority=3 if state in ('Running','Starting','Preparing') else 2 if active else 1
                    if state!='Rolled back' and (focus is None or priority>focus[0]):
                        focus=(priority,row,state)
            # Older APKs require exactly three entries (or fewer if empty)
            # in "recent". Keep those intact for Resume and Quick actions.
            counts['recentThreads']+=1
            if len(groups['recentThreads'])<8:
                groups['recentThreads'].append(dict(id=item['id'],changed=item['changed'],
                    title=' '.join(item['title'].split()) or 'Untitled',state=recent_state(db,item)))
            # Thread edits can move a chat up in Recents. Finished is ordered
            # by the latest successful run's actual completion time instead.
            end_order=item.pop('end_order')
            if item['state']=='completed' and not item['request'] and end_order is not None:
                finished.append((end_order,item['id'],item['title'],item['ended']))
            request=item.pop('request')
            run=item.pop('run_id')
            if not item['state'] and not request:
                continue
            group=None
            if request or item['state']=='waiting':
                item['state']='Question' if request=='user_input' else 'Approval' if request else 'Waiting'
                group='inbox'
            else:
                if item['state'] in ('running','queued','starting','preparing'):
                    group='running'
                item['state']=item['state'].capitalize()
            include=[]
            for target in (['recent',group] if group else ['recent']):
                counts[target]+=1
                if len(groups[target])<3:
                    include.append(target)
            if not include:
                continue
            item['title']=' '.join(item['title'].split()) or 'Untitled'
            item.update(activity(db,run))
            for target in include:
                groups[target].append({k:v for k,v in item.items() if v is not None})
        # Only send fields the compact widget displays or needs to open a chat.
        groups['finished']=[{'id':tid,'title':' '.join(title.split()) or 'Untitled','ended':ended}
                            for _,tid,title,ended in sorted(finished,reverse=True)[:5]]
        counts['finished']=len(finished)
        if include_agent:
            groups['agent']=None
            if focus:
                _,row,state=focus
                groups['agent']=timeline(db,row,state,activity(db,row['run_id'])['phase'])
    finally:
        db.close()
    return {'version':1,'environment':(data/'environment-id').read_text().strip(),
            'counts':dict(counts),**stats,**groups}

def epoch(value):
    if not isinstance(value,str):
        raise ValueError('Invalid timestamp')
    stamp=dt.datetime.fromisoformat(value.replace('Z','+00:00'))
    if stamp.tzinfo is None:
        raise ValueError('Missing time zone')
    return int(stamp.timestamp())

@lru_cache(maxsize=4)
def cached_windows(path,mtime_ns):
    # Cache only whitelisted values. No provider identifiers or account
    # details from the T3 cache belong in a widget snapshot.
    limits=json.loads(path.read_bytes())['usageLimits']
    windows=[]
    for window in limits['windows']:
        kind=window.get('kind')
        if kind not in ('weekly','session'):
            continue
        used=window.get('usedPercent')
        reset=window.get('resetsAt')
        windows.append((used,epoch(reset) if reset is not None else 0,kind))
    return epoch(limits['checkedAt']),windows

def dashboard_limits(directory=DATA.parent/'caches',now=None):
    now=time.time() if now is None else now
    result={}
    for provider,name in [('codex','codex.json'),('claude','claudeAgent.json')]:
        path=directory/name
        try:
            checked,windows=cached_windows(path,path.stat().st_mtime_ns)
            if not windows or not 0<=now-checked<86400:
                continue
            quota=tightest(windows,now)
            if quota:
                # T3 may refresh its cache only while the usage view is open.
                # A previous reading must always carry a visible time label.
                if now-checked>900:
                    quota['savedAt']=checked
                result[provider]=quota
        except (OSError,ValueError,AttributeError,TypeError,KeyError,OverflowError):
            continue
    return result

def widget_status(include_credits, include_agent=False, refresh=False, include_limits=False):
    status = snapshot(include_agent=include_agent)
    credits = {}
    if include_credits:
        credits = CREDITS.read(refresh).copy()
        status['codexCredits'] = {key:credits[key] for key in ('balance','unlimited','stale') if key in credits}
    if include_limits:
        status['limits'] = dashboard_limits()
        quota = credits.get('quota')
        if quota and not credits.get('stale') and (not quota['reset'] or quota['reset']>time.time()):
            status['limits']['codex'] = quota
    return status

def encode(status):
    return json.dumps(status,separators=(',',':'),ensure_ascii=False).encode()

def activity_key(status):
    # Streaming text changes updated_at constantly, even when the widget
    # still reads "now". Preserve row order and all non-timestamp fields.
    key=status.copy()
    for group in ('recentThreads','recent','running','inbox'):
        if group in status:
            key[group]=[{k:v for k,v in row.items() if k!='changed'} for row in status[group]]
    return key

def changes(read=snapshot, interval=2, heartbeat=20, efficient=False):
    last=sent=None
    deadline=next_clock=0
    while True:
        current=read()
        key=activity_key(current) if efficient else current
        now=time.monotonic()
        if key!=last or (now>=next_clock and current!=sent):
            yield b'data: '+encode(current)+b'\n\n'
            last,sent=key,current
            next_clock=now+60
            deadline=now+heartbeat
        elif now>=deadline:
            yield b': alive\n\n'
            deadline=now+heartbeat
        time.sleep(interval)

def valid_host(host):
    label = r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
    return re.fullmatch(rf"{label}\.{label}\.ts\.net", host) is not None


def connect_page(host):
    # Use only the Mac name saved at installation. Never reflect a request header.
    if not valid_host(host):
        raise ValueError("Invalid Tailscale address")
    return ("""<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Connect T3 Widgets</title>
<style>
body{background:#0a0a0a;color:#f5f5f5;font:16px/1.5 system-ui;margin:12vh auto;padding:0 24px;max-width:410px}
h1{font-size:30px;letter-spacing:-1px;margin:36px 0 10px}p{color:#aaa}
strong{font-size:24px}a{color:white;text-decoration:none}
section{background:#171717;border:1px solid #333;border-radius:14px;padding:16px;overflow-wrap:anywhere;user-select:all}
.button{display:block;background:white;color:black;font-weight:600;text-align:center;border-radius:28px;padding:14px;margin-top:24px}
</style><body><strong>T3 Widgets</strong><h1>Connect your Mac</h1>
<p>Check the address, then confirm the connection in the app. You can also paste this address manually.</p>
<section>""" + host + """</section>
<a class="button" href="t3widgets://connect/""" + host + """">Open T3 Widgets</a>
<p>Need the app? <a href="https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets.apk">Download the APK ↗</a></p>
</body></html>""").encode()


class Handler(BaseHTTPRequestHandler):
    server_version = "T3Widgets"
    sys_version = ""

    def log_message(self, *args):
        pass

    def reply(self, status, body=b"", mime="text/plain"):
        self.send_response(status)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "private, no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'")
        if mime == "application/vnd.android.package-archive":
            self.send_header("Content-Disposition", 'attachment; filename="T3-Widgets.apk"')
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def stream(self):
        self.close_connection=True
        self.connection.settimeout(15)
        self.send_response(200)
        self.send_header("Content-Type","text/event-stream")
        self.send_header("Cache-Control","private, no-store, no-transform")
        self.send_header("X-Content-Type-Options","nosniff")
        self.send_header("Connection","close")
        self.end_headers()
        if self.command=="HEAD":
            return
        try:
            # Older APKs have a 38-second read timeout.
            efficient=self.headers.get("X-T3-Stream")=="efficient"
            credits=self.headers.get("X-T3-Credits")=="1"
            agent=self.headers.get("X-T3-Agent")=="1"
            limits=self.headers.get("X-T3-Limits")=="1"
            def read():
                return widget_status(credits,agent,include_limits=limits)
            events=changes(read,interval=5,heartbeat=90,efficient=True) if efficient else changes(read)
            for event in events:
                self.wfile.write(event)
                self.wfile.flush()
        except (OSError,ValueError,sqlite3.Error):
            # A disconnected phone or a temporarily unavailable T3 database.
            return

    def do_GET(self):
        # Tailscale Serve authenticates the peer and strips client-supplied
        # identity headers. The upstream socket is bound to loopback only.
        login = self.headers.get("Tailscale-User-Login", "")
        if not login or not hmac.compare_digest(hashlib.sha256(login.encode()).hexdigest(), self.server.owner):
            return self.reply(403, b"Connect through Tailscale using the owner's account.")
        path = urlsplit(self.path).path
        if path == "/connect":
            return self.reply(200, connect_page(self.server.mac), "text/html; charset=utf-8")
        if path == "/" + APK and (ROOT/APK).is_file():
            return self.reply(200, (ROOT/APK).read_bytes(), "application/vnd.android.package-archive")
        if self.headers.get("X-T3-Widgets") != "1":
            return self.reply(404)
        if path == "/v1/events":
            return self.stream()
        if path != "/v1/status":
            return self.reply(404)
        try:
            payload = encode(widget_status(self.headers.get("X-T3-Credits")=="1",
                                           self.headers.get("X-T3-Agent")=="1", refresh=True,
                                           include_limits=self.headers.get("X-T3-Limits")=="1"))
        except (OSError, ValueError, sqlite3.Error):
            return self.reply(503, b"Status unavailable")
        self.reply(200, payload, "application/json; charset=utf-8")

    do_HEAD = do_GET

if __name__ == "__main__":
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    server.owner = (ROOT/"owner.sha256").read_text().strip()
    server.mac = (ROOT/"mac-host").read_text().strip()
    server.serve_forever()
