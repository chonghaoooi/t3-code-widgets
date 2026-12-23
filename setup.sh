#!/bin/zsh
# Build for this Mac, then install the private bridge. --check makes no changes.
set -eu
set -o pipefail
cd "${0:A:h}"

if [[ $# -gt 1 || ( $# -eq 1 && "$1" != --check ) ]]; then
  echo 'Usage: ./setup.sh [--check]' >&2
  exit 2
fi

problems=0
missing() {
  print -u2 -- "  - $1"
  problems=1
}

[[ "$OSTYPE" == darwin* ]] || { echo 'Setup requires macOS.' >&2; exit 1; }
xcode-select -p >/dev/null 2>&1 || missing 'Install the Command Line Tools with xcode-select --install.'
if [[ -z "${JAVA_HOME:-}" && -f local.properties ]]; then
  JAVA_HOME=$(sed -n 's/^widget.java.home=//p' local.properties)
fi
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17 2>/dev/null || true)}"
if [[ -z "$JAVA_HOME" || ! -x "$JAVA_HOME/bin/javac" ]] || ! "$JAVA_HOME/bin/javac" -version 2>&1 | grep -Eq '^javac 17([. ]|$)'; then
  missing 'Set JAVA_HOME to a JDK 17 installation.'
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
[[ -r "$ANDROID_HOME/platforms/android-35/android.jar" ]] || missing 'Install Android SDK Platform 35 or set ANDROID_HOME.'
[[ -x "$ANDROID_HOME/build-tools/34.0.0/apksigner" ]] || missing 'Install Android SDK Build-Tools 34.0.0.'
[[ -r "$HOME/.t3/userdata/statev2.sqlite" && -s "$HOME/.t3/userdata/environment-id" ]] || missing 'Start T3 Code on this Mac to create its v2 database and environment ID.'
if ! command -v tailscale >/dev/null; then
  missing 'Install the Tailscale CLI and sign in on this Mac.'
elif ! tailscale status --json 2>/dev/null | /usr/bin/python3 -c '
import json, sys
s = json.load(sys.stdin)
me = s.get("Self") or {}
owner = s.get("User", {}).get(str(me.get("UserID")), {})
sys.exit(0 if s.get("BackendState") == "Running" and me.get("DNSName") and owner.get("LoginName") else 1)
' 2>/dev/null; then
  missing 'Connect Tailscale on the Mac with a user account and enable MagicDNS.'
fi
if (( problems )); then
  echo 'See docs/setup.md for prerequisites.' >&2
  exit 1
fi
echo 'Mac prerequisites found.'
if (( $# )); then exit 0; fi

echo 'Building and verifying the Android app…'
./build.sh
echo 'Installing the login agent and configuring Tailscale Serve on HTTPS port 9453…'
./bridge/install.sh
