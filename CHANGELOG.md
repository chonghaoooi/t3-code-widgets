# Changelog

## [1.13](https://github.com/chonghaoooi/t3-code-widgets/releases/tag/v1.13) · December 24, 2026

- Allow notifications to get one alert per newer stable Android release. Tap the alert to review the latest version in Settings before downloading.
- Android schedules a daily check when the phone is online and the battery is healthy. **Settings → Release alerts** works even without a paired Mac or a pinned widget.
- Turn off release alerts anytime. Manual checks and automatic widget refresh stay available.

## [1.12](https://github.com/chonghaoooi/t3-code-widgets/releases/tag/v1.12) · December 24, 2026

- Open **Settings** from the gallery or Mac setup screen. Tap **Check for updates** to check GitHub for a newer stable Android release.
- See the download size and release notes before opening the APK link. Android asks you to confirm the update. The app skips older versions and warns about custom signing keys.
- **Automatic refresh** for your widgets now lives in Settings. It keeps your previous preference. App update checks run only on request.

## 1.11 · December 24, 2026

These widget changes are included in the 1.12 public release.

- **Usage & credits** shows Codex credits and the remaining Codex and Claude limits with local reset times. Stretch it taller for a seven-day chart of completed runs.
- **Recent threads** gives wide widgets a line for each title and a separate status. On Android 12 or later, scroll through up to eight recent threads and tap a row to reopen it.
- The gallery opens with those two widgets. Find standalone credits, weekly activity, model activity and the rest under **More widgets**.
- Both widgets share the current Mac connection. Existing 1.9 and 1.10 bridges need no changes.

## [1.10](https://github.com/chonghaoooi/t3-code-widgets/releases/tag/v1.10) · December 23, 2026

- Download a signed Android APK and connect it to your own Mac. The Mac kit now installs only the bridge.
- Scan the Mac’s QR code or enter its Tailscale name. T3 Widgets checks the feed before saving a connection.
- Use **Mac** in the gallery to switch or forget a machine. Until setup finishes, pinned widgets open the connection screen and background updates stay off.
- Existing 1.9 bridges support manual pairing. [Read the upgrade guide](docs/setup.md#upgrade).

## [1.9](https://github.com/chonghaoooi/t3-code-widgets/releases/tag/v1.9) · December 23, 2026

Changes since the previous published source at [1.5](https://github.com/chonghaoooi/t3-code-widgets/commit/89dffcdaf8cc7bb6327fe101e54b63f069fe6e10).

- **Dashboard** puts the thread that needs attention above running and completed counts and Codex credits. A taller layout adds default Codex and Claude usage limits with reset times.
- **Agent** follows assistant replies and grouped tool activity. Android 12 and later support scrolling. When idle, the larger layout shows seven days of activity and median runtime.
- **Codex credits** shows the default CLI account's remaining balance and opens Usage in T3 Code.
- **Recent threads** and Agent fit side by side at two columns each. The gallery shows a five-column layout with individual Add buttons.
- **Quieter headers** remove the repeated connection dot and “Live” label. Status colors still distinguish a running thread from a pending request or failure.
- **Private updates** request Agent text only when pinned and keep it out of the saved snapshot. Credit and quota checks share the existing connection.
- **Mac setup** checks prerequisites, builds a personally signed APK and installs the bridge with one command.

[Upgrade the app and bridge together](docs/setup.md#upgrade) · [Compare changes](https://github.com/chonghaoooi/t3-code-widgets/compare/89dffcdaf8cc7bb6327fe101e54b63f069fe6e10...v1.9)
