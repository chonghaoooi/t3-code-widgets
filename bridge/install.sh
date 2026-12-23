#!/bin/zsh
set -eu
set -o pipefail
umask 077
cd "${0:A:h}"
dest="$HOME/Library/Application Support/T3 Widgets"
label=local.kenny.t3widgets
agent="$HOME/Library/LaunchAgents/$label.plist"
domain="gui/$(id -u)"
cli=$(command -v tailscale || true)
if [[ -z "$cli" ]]; then cli=/Applications/Tailscale.app/Contents/MacOS/Tailscale; fi
if [[ ! -x "$cli" ]]; then
  echo 'Install Tailscale and sign in on your Mac and phone, then retry.' >&2
  exit 1
fi
host=$("$cli" status --json | /usr/bin/python3 -B -c '
import json, sys
from feed import valid_host
s=json.load(sys.stdin)
me=s.get("Self") or {}
name=s.get("User",{}).get(str(me.get("UserID")),{}).get("LoginName")
host=(me.get("DNSName") or "").lower().rstrip(".")
if s.get("BackendState")!="Running" or not name or not valid_host(host):
    sys.exit("Sign in to Tailscale with a user account and enable MagicDNS.")
print(host)
')
# Never replace an unrelated route or a publicly exposed Funnel.
"$cli" serve status --json | /usr/bin/python3 -B -c '
import json, sys
s=json.load(sys.stdin) or {}
routes=[v.get("Handlers") for k,v in (s.get("Web") or {}).items() if k.endswith(":9453")]
funnel=any(v for k,v in (s.get("AllowFunnel") or {}).items() if k.endswith(":9453"))
if funnel or (("9453" in (s.get("TCP") or {}) or routes) and routes!=[{"/":{"Proxy":"http://127.0.0.1:17453"}}]):
    sys.exit("Tailscale port 9453 is in use by another service. Free it before setup.")
'
if ! launchctl print "$domain/$label" >/dev/null 2>&1; then
  /usr/bin/python3 -B -c '
import socket,sys
try:
    with socket.socket() as check:
        check.bind(("127.0.0.1",17453))
except OSError:
    sys.exit("Local port 17453 is in use. Free it before installing the bridge.")
'
fi
if [[ "${1:-}" == --check ]]; then
  echo 'Mac prerequisites found.'
  exit 0
fi
mkdir -p "$dest" "$HOME/Library/LaunchAgents"
"$cli" status --json | /usr/bin/python3 -B -c '
import hashlib, json, sys
s=json.load(sys.stdin)
me=s["Self"]
name=s["User"][str(me["UserID"])]["LoginName"]
if not name or me["DNSName"].lower().rstrip(".")!=sys.argv[1]:
    sys.exit("Tailscale identity changed. Run setup again.")
print(hashlib.sha256(name.encode()).hexdigest())' "$host" > "$dest/owner.pending"
mv "$dest/owner.pending" "$dest/owner.sha256"
printf '%s\n' "$host" > "$dest/mac-host"
cp agent.py credits.py feed.py "$dest/"
/usr/bin/python3 - "$label" "$dest" "$agent" <<'PY'
import plistlib,sys
label,dest,file=sys.argv[1:]
with open(file,"wb") as f:
    plistlib.dump(dict(Label=label, ProgramArguments=["/usr/bin/python3","-B",dest+"/feed.py"],
                       RunAtLoad=True,KeepAlive=True,ThrottleInterval=15,
                       ProcessType="Background",StandardErrorPath=dest+"/errors.log"), f)
PY
if launchctl print "$domain/$label" >/dev/null 2>&1; then
  launchctl kickstart -k "$domain/$label"
else
  launchctl bootstrap "$domain" "$agent"
fi
"$cli" serve --bg --yes --https=9453 http://127.0.0.1:17453
url="https://$host:9453/connect"
curl --retry 5 --retry-all-errors --retry-delay 1 --max-time 5 -fsSI "$url" >/dev/null
printf '\nOpen T3 Widgets on Android and enter this Mac address\n\n  %s\n\nPrivate setup link   %s\n' "$host" "$url"
if /usr/bin/swift pair.swift "$url" "$dest/Connect.png"; then
  echo 'Or scan the QR code with your phone camera, then tap Open T3 Widgets.'
  open -a Preview "$dest/Connect.png" || echo "QR code saved in $dest/Connect.png"
else
  echo 'QR preview unavailable. Use the Mac address above.'
fi
