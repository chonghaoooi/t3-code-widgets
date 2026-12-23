#!/bin/zsh
set -eu
umask 077
cd "${0:A:h}"
dest="$HOME/Library/Application Support/T3 Widgets"
label=local.kenny.t3widgets
agent="$HOME/Library/LaunchAgents/$label.plist"
domain="gui/$(id -u)"
mkdir -p "$dest" "$HOME/Library/LaunchAgents"
tailscale status --json | /usr/bin/python3 -c '
import hashlib, json, sys
s=json.load(sys.stdin)
name=s["User"][str(s["Self"]["UserID"])]["LoginName"]
assert name
print(hashlib.sha256(name.encode()).hexdigest())' > "$dest/owner.sha256"
cp agent.py credits.py feed.py "$dest/"
if [[ -f ../T3-Widgets.apk ]]; then
  cp ../T3-Widgets.apk "$dest/pending"
  mv "$dest/pending" "$dest/T3-Widgets.apk"
fi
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
tailscale serve --bg --yes --https=9453 http://127.0.0.1:17453
host=$(tailscale status --json | /usr/bin/python3 -c 'import json,sys;print(json.load(sys.stdin)["Self"]["DNSName"].rstrip("."))')
url="https://$host:9453/T3-Widgets.apk"
if [[ -f "$dest/T3-Widgets.apk" ]]; then
  curl --retry 5 --retry-all-errors --retry-delay 1 --max-time 5 -fsSI "$url" >/dev/null
  printf 'Private Android download   %s\n' "$url"
fi
