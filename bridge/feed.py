"""Read-only, account-restricted feed behind Tailscale Serve."""
import datetime as dt
import hashlib
import hmac
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import sqlite3
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parent
DATA = Path.home() / ".t3" / "userdata"
APK = "T3-Widgets.apk"
PORT = 17453

# Work on top-level threads, including forks. Keep requests ahead of queued
# follow-up runs and avoid transmitting any prompt, transcript or tool data.
THREADS = """
SELECT t.thread_id AS id, substr(t.title,1,96) AS title, substr(p.title,1,44) AS project,
       t.updated_at AS changed,
       (SELECT q.kind FROM orchestration_v2_projection_runtime_requests q
        WHERE q.thread_id=t.thread_id AND q.status='pending' AND q.kind!='auth_refresh'
        ORDER BY q.created_at DESC LIMIT 1) AS request,
       (SELECT r.status FROM orchestration_v2_projection_runs r
        WHERE r.thread_id=t.thread_id AND r.status!='rolled_back'
        ORDER BY (r.status IN ('running','preparing','starting','waiting')) DESC,
                 r.ordinal DESC LIMIT 1) AS state
FROM orchestration_v2_projection_threads t JOIN projection_projects p USING(project_id)
WHERE t.deleted_at IS NULL AND t.archived_at IS NULL
  AND p.deleted_at IS NULL AND p.archived_at IS NULL
  AND json_extract(t.payload_json,'$.lineage.relationshipToParent') IS NOT 'subagent'
  AND COALESCE(json_extract(t.payload_json,'$.lineage.sideChat'),0)=0
ORDER BY t.updated_at DESC
"""
DAYS = """
SELECT date(r.completed_at,'localtime') day, count(*) n
FROM orchestration_v2_projection_runs r
JOIN orchestration_v2_projection_threads t USING(thread_id)
JOIN projection_projects p USING(project_id)
WHERE r.status='completed' AND r.completed_at >= ?
  AND t.deleted_at IS NULL AND p.deleted_at IS NULL
  AND json_extract(t.payload_json,'$.lineage.relationshipToParent') IS NOT 'subagent'
  AND COALESCE(json_extract(t.payload_json,'$.lineage.sideChat'),0)=0
GROUP BY day
"""

def snapshot(data=DATA):
    today = dt.date.today()
    days = [today - dt.timedelta(days=i) for i in range(6,-1,-1)]
    start = dt.datetime.combine(days[0], dt.time()).astimezone(dt.timezone.utc)
    db = sqlite3.connect((data / "statev2.sqlite").as_uri() + "?mode=ro", uri=True, timeout=1)
    try:
        db.row_factory = sqlite3.Row
        db.execute("PRAGMA query_only=ON")
        db.execute("BEGIN")
        totals = dict(db.execute(DAYS, (start.strftime("%Y-%m-%dT%H:%M:%S.000Z"),)))
        groups = {"running": [], "inbox": [], "recent": []}
        for row in db.execute(THREADS):
            item = dict(row)
            request = item.pop("request")
            if not item["state"] and not request:
                continue
            item["title"] = " ".join(item["title"].split()) or "Untitled"
            if request or item["state"] == "waiting":
                item["state"] = {"user_input":"Question", "command":"Approval",
                                 "file_change":"Approval"}.get(request, "Waiting")
                groups["inbox"].append(item)
            elif item["state"] in ("running", "queued", "starting", "preparing"):
                item["state"] = item["state"].capitalize()
                groups["running"].append(item)
            else:
                item["state"] = item["state"].capitalize()
            groups["recent"].append(item)
    finally:
        db.close()
    return {"version":1, "environment":(data/"environment-id").read_text().strip(),
            "week":[totals.get(day.isoformat(),0) for day in days], "weekday":today.weekday(),
            "counts":{k:len(v) for k,v in groups.items()},
            **{k:v[:3] for k,v in groups.items()}}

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
        self.send_header("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
        if mime == "application/vnd.android.package-archive":
            self.send_header("Content-Disposition", 'attachment; filename="T3-Widgets.apk"')
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def do_GET(self):
        # Tailscale Serve authenticates the peer and strips client-supplied
        # identity headers. The upstream socket is bound to loopback only.
        login = self.headers.get("Tailscale-User-Login", "")
        if not login or not hmac.compare_digest(hashlib.sha256(login.encode()).hexdigest(), self.server.owner):
            return self.reply(403, b"Connect through Tailscale using the owner's account.")
        path = urlsplit(self.path).path
        if path == "/" + APK and (ROOT/APK).is_file():
            return self.reply(200, (ROOT/APK).read_bytes(), "application/vnd.android.package-archive")
        if path != "/v1/status" or self.headers.get("X-T3-Widgets") != "1":
            return self.reply(404)
        try:
            payload = json.dumps(snapshot(), separators=(",",":"), ensure_ascii=False).encode()
        except (OSError, ValueError, sqlite3.Error):
            return self.reply(503, b"Status unavailable")
        self.reply(200, payload, "application/json; charset=utf-8")

    do_HEAD = do_GET

if __name__ == "__main__":
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    server.owner = (ROOT/"owner.sha256").read_text().strip()
    server.serve_forever()
