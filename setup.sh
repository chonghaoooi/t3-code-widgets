#!/bin/zsh
# The public Android app pairs at runtime. This installs only the Mac bridge.
set -eu
cd "${0:A:h}"
if [[ $# -gt 1 || ( $# -eq 1 && "$1" != --check ) ]]; then
  echo 'Usage: ./setup.sh [--check]' >&2
  exit 2
fi
[[ "$OSTYPE" == darwin* ]] || { echo 'Setup requires macOS.' >&2; exit 1; }
if ! xcode-select -p >/dev/null 2>&1; then
  echo 'Run xcode-select --install to get the macOS Command Line Tools, then retry.' >&2
  exit 1
fi
if [[ ! -r "$HOME/.t3/userdata/statev2.sqlite" || ! -s "$HOME/.t3/userdata/environment-id" ]]; then
  echo 'Open T3 Code on this Mac to create its v2 database and environment ID, then retry.' >&2
  exit 1
fi
exec ./bridge/install.sh "$@"
