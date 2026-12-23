"""Read the balance and quota of the Mac's default Codex CLI account."""
import json
import os
from pathlib import Path
import re
import subprocess
import threading
import time


def codex_bucket(result):
    buckets = result.get("rateLimitsByLimitId") or {}
    limits = buckets.get("codex") or result.get("rateLimits") or {}
    return limits if limits.get("limitId") in (None, "codex") else {}


def balance(result):
    # Reset credits and usage percentages are independent of purchased credits.
    credits = codex_bucket(result).get("credits") or {}
    if credits.get("unlimited") is True:
        return {"unlimited": True}
    value = credits.get("balance")
    if isinstance(value, str) and re.fullmatch(r"-?[0-9]{1,15}(?:\.[0-9]{1,24})?", value):
        return {"balance": value}
    return {}


def tightest(windows, now):
    # An expired window needs a fresh reading. Ties use the later reset.
    for used, reset, kind in windows:
        if type(used) not in (int, float) or not 0 <= used <= 100:
            return None
        if type(reset) is not int or (reset and reset <= now):
            return None
    if not windows:
        return None
    used, reset, kind = max(windows)
    return dict(kind=kind, left=100-used, reset=reset)


def reading(result):
    value = balance(result)
    bucket = codex_bucket(result)
    windows = []
    for name in ("primary", "secondary"):
        window = bucket.get(name)
        if not isinstance(window, dict):
            continue
        duration = window.get("windowDurationMins")
        if duration in (300, 10080):
            reset = window.get("resetsAt")
            windows.append((window.get("usedPercent"), 0 if reset is None else reset,
                            "session" if duration == 300 else "weekly"))
    quota = tightest(windows, time.time())
    if quota:
        value["quota"] = quota
    return value


def read_codex():
    # launchd doesn't inherit the interactive shell's PATH. Let the CLI
    # handle authentication itself. Never read or forward its credentials.
    env = os.environ.copy()
    env["PATH"] = os.pathsep.join([str(Path.home()/".local/bin"), "/opt/homebrew/bin",
                                  "/usr/local/bin", env.get("PATH", os.defpath)])
    messages = [
        {"method": "initialize", "id": 1,
         "params": {"clientInfo": {"name": "t3_widgets", "version": "1.10"}}},
        {"method": "initialized"},
        {"method": "account/rateLimits/read", "id": 2, "params": {"excludeResetCreditDetails": True}},
    ]
    with subprocess.Popen(["codex", "app-server", "--stdio"], env=env, cwd=Path.home(),
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL) as proc:
        # Bound a failed read below the Android snapshot timeout. Keep stdin
        # open until the reply, since EOF tells the app server to shut down.
        timer = threading.Timer(2.4, proc.kill)
        timer.start()
        try:
            proc.stdin.write(b"".join(json.dumps(m).encode() + b"\n" for m in messages))
            proc.stdin.flush()
            for line in proc.stdout:
                reply = json.loads(line)
                if reply.get("id") == 2:
                    return reading(reply.get("result") or {})
            raise OSError("Codex did not respond")
        finally:
            try:
                proc.stdin.close()
                proc.wait(timeout=0.2)
            except (OSError, subprocess.TimeoutExpired):
                proc.kill()
            finally:
                timer.cancel()


class CreditCache:
    """One on-demand check across all streams, with no background poller."""
    def __init__(self):
        self.lock = threading.Lock()
        self.checked = self.succeeded = float("-inf")
        self.value = {}

    def read(self, refresh=False):
        with self.lock:
            now = time.monotonic()
            if now - self.checked >= (10 if refresh else 60):
                try:
                    self.value = read_codex()
                    self.succeeded = now
                except (OSError, ValueError, AttributeError, subprocess.SubprocessError):
                    # A stalled CLI must not take down the other widgets.
                    if now - self.succeeded > 600:
                        self.value = {}
                    elif self.value:
                        self.value = dict(self.value, stale=True)
                self.checked = now
            return self.value
