# Contributing

[Report a bug or suggest a widget](https://github.com/chonghaoooi/t3-code-widgets/issues/new/choose). Include the Android version, launcher, grid and widget size for layout issues. Please use made-up thread titles and example balances. Issues and pull requests are public.

## Run the checks

Use JDK 17, Android SDK Platform 35, Build-Tools 34.0.0 and Python 3.9 or newer. The fixture tests work without Tailscale, a signing key or a running T3 Code instance. The first run downloads dependencies.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
python3 -B bridge/test_feed.py
```

- Android uses Java and RemoteViews. Robolectric renders examples in `app/build/previews/` and checks tap targets, layouts, caching, reconnects and screen-off behavior.
- The Python bridge tests use a temporary SQLite database to check thread ordering, transcript filtering, event framing, timestamp batching, heartbeats and usage caching.
- For an optional end-to-end check after [installing your own bridge](docs/setup.md), run `T3_TEST_DEVICE=1 ./build.sh :app:testDebugUnitTest --rerun-tasks` on the Mac. This exercises the real connection and is skipped in CI.
- To test the public release lookup, run `T3_TEST_GITHUB=1 ./build.sh :app:testDebugUnitTest --tests '*UpdateTest'`. The optional test requests GitHub’s latest stable release metadata. Normal tests use local fixtures.

## Android release format

Increase Android’s version code for each release. Match the version name in the Git tag, for example `1.12` and `v1.12`. The checker accepts two or three numeric components. Publish the signed `T3-Widgets.apk` on the stable release marked latest. Keep the signing key consistent. The updater compares the installed certificate with the public release fingerprint before offering a download.

## Build your own signed APK

Run `./build.sh` on macOS with the developer tools above. It generates a local signing key under `~/.android/t3-widgets/` if one does not exist, verifies the APK and prints its path. Retain this key for updates. Machine addresses are chosen on the phone. Only the optional device test uses `T3_WIDGET_HOST`.

## Before opening a pull request

Test narrow and wide widgets and include a sample preview for visual changes. Check the offline and empty states too. Use the existing shared connection for new data and request sensitive fields only when needed.

Keep private APKs, installation links, QR codes, signing files, local properties and real chat screenshots out of commits and reports. Check `git diff --cached` before pushing.
