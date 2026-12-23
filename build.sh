#!/bin/zsh
set -eu
set -o pipefail
cd "${0:A:h}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [[ -z "${JAVA_HOME:-}" && -f local.properties ]]; then
  JAVA_HOME=$(sed -n 's/^widget.java.home=//p' local.properties)
fi
export JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}"
export PATH="$JAVA_HOME/bin:$PATH"
# Only the optional device test needs the Mac address. Never compile it into an APK.
if [[ "${T3_TEST_DEVICE:-}" == 1 && -z "${T3_WIDGET_HOST:-}" ]]; then
  T3_WIDGET_HOST=$(tailscale status --json | /usr/bin/python3 -c 'import json,sys;print(json.load(sys.stdin)["Self"]["DNSName"].rstrip("."))')
  export T3_WIDGET_HOST
fi
if (( $# )); then
  exec ./gradlew "$@"
fi
(
  umask 077
  key="$HOME/.android/t3-widgets"
  mkdir -p "$key"
  if [[ ! -f "$key/release.p12" ]]; then
    openssl rand -hex 24 > "$key/password"
    keytool -genkeypair -keystore "$key/release.p12" -storetype PKCS12 -alias widgets -keyalg RSA -keysize 3072 -validity 11000 -dname "CN=T3 Widgets Local" -storepass:file "$key/password"
  fi
)
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
"$ANDROID_HOME/build-tools/34.0.0/apksigner" verify --verbose "$apk"
echo "Signed APK   $apk"
