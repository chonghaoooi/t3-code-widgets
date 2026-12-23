<p align="center">
  <a href="docs/widgets.md"><img src="docs/images/cover.jpg" width="100%" alt="T3 Code Widgets for Android. Dashboard above Agent and Recent threads on a five-column home screen."></a>
</p>

<p align="center">
  <a href="https://github.com/chonghaoooi/t3-code-widgets/releases/latest"><img src="https://img.shields.io/github/v/release/chonghaoooi/t3-code-widgets?label=release&amp;labelColor=212126&amp;color=346bf1" alt="Latest release"></a>
  <a href="https://github.com/chonghaoooi/t3-code-widgets/actions/workflows/checks.yml"><img src="https://github.com/chonghaoooi/t3-code-widgets/actions/workflows/checks.yml/badge.svg?branch=main" alt="Build and test status"></a>
  <a href="docs/setup.md"><img src="https://img.shields.io/badge/Android-8%2B-202124?logo=android&amp;logoColor=white&amp;labelColor=212126" alt="Android 8 or later"></a>
  <a href="docs/setup.md"><img src="https://img.shields.io/badge/Host-macOS-202124?logo=apple&amp;logoColor=white&amp;labelColor=212126" alt="macOS host"></a>
</p>

<p align="center">
  <strong><a href="https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets.apk">Download Android APK</a></strong> &nbsp; · &nbsp;
  <strong><a href="https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets-Mac.zip">Mac setup kit</a></strong> &nbsp; · &nbsp;
  <a href="docs/setup.md">Install guide</a> &nbsp; · &nbsp;
  <a href="docs/widgets.md">All 14 widgets</a> &nbsp; · &nbsp;
  <a href="CHANGELOG.md">What's new</a>
</p>

**T3 Code Widgets** puts your Mac’s [T3 Code](https://github.com/pingdotgg/t3code) threads on your Android home screen. See which run needs an approval, read the latest agent reply, or tap a thread to continue in the [official Android app](https://play.google.com/store/apps/details?id=com.t3tools.t3code).

## Start with three widgets

| Where | Widget | What you get |
| --- | --- | --- |
| Top · 5 × 2 | **Dashboard** | The question or approval waiting for you, running count, completed runs today and Codex credits. |
| Left · 3 × 4 | **Agent** | Scroll through replies and grouped activity. When work stops, see the past week and start a chat. |
| Right · 2 × 4 | **Recent threads** | Up to eight threads with status and age. Tap a row to open it. |

On a four-column grid, give Agent and Recent threads two columns each. Stretch Dashboard to three rows for Codex and Claude limits and reset times.

<p align="center">
  <a href="docs/widgets.md#credits-and-limits"><img src="docs/images/limits.png" width="46%" alt="Expanded Dashboard with Codex weekly and Claude session limits"></a>
  &nbsp;
  <a href="docs/widgets.md#activity-and-shortcuts"><img src="app/src/main/res/drawable-xxhdpi/preview_workspace.png" width="40%" alt="Workspace with an approval, two runs and a seven-day activity chart"></a>
</p>

## Install

One APK works with any supported Mac. You can switch Macs from the gallery. No Android SDK, Java or personal signing key is needed.

1. **On Android 8 or later**, [download the signed APK](https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets.apk), install **T3 Widgets** and sign in to [Tailscale](https://tailscale.com/download/android).
2. **On your Mac**, open T3 Code and sign in to the same Tailscale account. Unzip the [Mac kit](https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets-Mac.zip) and run `./setup.sh` from that folder in Terminal.
3. **Connect** by scanning the QR code with your phone’s camera. Tap **Open T3 Widgets**, check the address and tap **Connect**. You can also enter the address printed in Terminal.
4. Tap **Add** for each widget. Hold and drag its edges to resize it.

Already running the 1.9 bridge? Enter your Mac’s full Tailscale name or paste your old private APK link in the new app. [See upgrade instructions](docs/setup.md#upgrade).

## Updates and privacy

All widgets share one connection. While the phone is unlocked, the Mac checks for changes every five seconds. The stream pauses when the screen turns off. Switch off **Automatic updates** for a shared refresh about every 30 minutes.

Only pin **Agent** if you're comfortable seeing assistant replies on the home screen. The other widgets use thread metadata and optional usage figures. All previews here use sample data.

[Setup and troubleshooting](docs/setup.md) · [Privacy and removal](docs/setup.md#privacy) · [Contributing](CONTRIBUTING.md) · [Report a bug](https://github.com/chonghaoooi/t3-code-widgets/issues/new/choose)

---

Independent companion for T3 Code. The T3 mark comes from T3 Tools Inc. and is covered by its [upstream license](app/src/main/assets/T3-LICENSE.txt).
