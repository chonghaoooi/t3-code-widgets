# Set up T3 Code Widgets

[Home](../README.md) · [Widget gallery](widgets.md) · [Troubleshooting](#troubleshooting) · [Remove](#remove)

[Download the Android APK](https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets.apk) · [Download the Mac kit](https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/T3-Widgets-Mac.zip) · [Checksums](https://github.com/chonghaoooi/t3-code-widgets/releases/latest/download/SHA256SUMS)

The same APK pairs with your own Mac. The Mac runs T3 Code and serves a read-only feed through Tailscale. Keep it awake, logged in and online when you want updates.

## Prerequisites

- **Mac** with [T3 Code](https://github.com/pingdotgg/t3code) and [Tailscale](https://tailscale.com/download/mac). Launch T3 Code once. The bridge reads `statev2.sqlite` and `environment-id` in `~/.t3/userdata/`.
- **macOS Command Line Tools** for system Python and the optional QR preview. If needed, run `xcode-select --install` once. The Mac kit requires no Android developer tools or pip packages.
- **Android 8 or later** with [Tailscale](https://tailscale.com/download/android). Sign in with the same user account on both devices. Use a tailnet with MagicDNS and [Tailscale Serve](https://tailscale.com/kb/1312/serve) available.
- For chat shortcuts, install the [official T3 Code Android app](https://play.google.com/store/apps/details?id=com.t3tools.t3code) and connect it to the same Mac. Status widgets work independently. Scrolling in Recent threads and Agent requires Android 12 or newer.

## Install on Android

Download **T3-Widgets.apk** from the [latest release](https://github.com/chonghaoooi/t3-code-widgets/releases/latest). Tap the download to install. Allow your browser to install this APK if Android asks. You can revoke that permission afterward. Open **T3 Widgets**. Widget refresh starts after you choose a Mac. Release alerts work independently.

## Set up the Mac

1. Download and unzip **T3-Widgets-Mac.zip**. In Terminal, type `cd` followed by a space, drag the extracted folder into Terminal and press Return.
2. Run `./setup.sh`. For a check without installing, run `./setup.sh --check` first.
3. Follow any Tailscale prompts to enable HTTPS. The installer prints the Mac’s full Tailscale name and a private link. It also generates a QR code locally and opens it in Preview when available.

The installer copies the bridge into `~/Library/Application Support/T3 Widgets/` and registers a login agent named `local.kenny.t3widgets`. It uses **17453** on loopback and **9453** on Tailscale. Run `tailscale serve status` to check for conflicting services. The setup script leaves an unrelated route on that port alone.

## Connect the phone

<img src="images/connect.png" width="300" alt="T3 Widgets asking for the Mac’s Tailscale address with a Connect button">

- **Scan** the QR with the phone’s camera. Open the private page and tap **Open T3 Widgets**. The link fills in the address. Check that it matches your Mac and tap **Connect**.
- **Or type** the full Tailscale name, such as `studio.example.ts.net`, into the app and tap **Connect**. The installer’s HTTPS link works too.

The app checks the Mac’s HTTPS certificate and requests a valid snapshot before saving the address. It uses HTTPS on port 9453 with redirects disabled. It never needs your T3 or Tailscale password.

When the gallery opens, tap **Add** for each widget. If your launcher doesn't offer pinning, hold an empty spot on the home screen and choose **Widgets → T3 Widgets**. See the [recommended layout](widgets.md).

## Switch or forget a Mac

Tap **Mac** next to **Refresh** in the gallery. Enter a different address and choose **Switch Mac**. The previous connection stays in place if verification fails. A successful switch replaces the cached snapshot and reconnects the pinned widgets. **Forget this Mac** clears the address and cached data on the phone and stops widget refresh. It keeps your release alert preference. The Mac bridge keeps running until you [remove it](#remove).

## Upgrade

<img src="images/settings.png" width="290" alt="Settings page with the installed T3 Widgets version, Check for updates and the Release alerts switch">

In **1.13 or later**, open the app after installing and allow notifications if Android asks. **Release alerts** is on by default when notifications are allowed. Android schedules a daily check of GitHub’s latest stable release. It can delay the check when the network is unavailable, battery is low or background work is restricted.

You’ll get one notification per newer version when its Android APK is ready. Tap it to open **Settings** and check the current release. To turn off background checks, switch off **Settings → Release alerts**. If notifications are blocked, tap the switch to allow them. This setting is separate from widget refresh.

In **1.12 or later**, you can always tap the gear at the top right of the gallery or Mac setup screen and choose **Check for updates**. Neither method needs your Mac or Tailscale.

- If a newer stable Android build is available, tap **Download**, open the APK in your browser’s downloads and confirm **Update** in Android. Your Mac connection and pinned widgets carry over.
- If your installed version is newer than the public release, keep it. You can check again after the next release. Drafts, prereleases and releases without an uploaded Android APK do not get a download button.
- The app requests public release metadata from GitHub. The request sends no Mac address, credit balance or thread data. **Release notes** opens GitHub separately.

For older versions, install the latest APK over the current app and select **Update**. If you used 1.9, enter the Mac’s Tailscale name or paste the private APK link from the old installer the first time. The 1.9 bridge supports manual connection. Run the new Mac kit to add QR setup. Later versions remember your selected Mac. The 1.11 widgets work with the 1.9 and 1.10 bridges. Open the gallery to add **Usage & credits**. Existing **Recent threads** widgets pick up the new design when resized.

If you built an older APK with your own signing key, Android cannot update it with a differently signed public APK. To preserve pinned widgets, [build from source](../CONTRIBUTING.md) with the original key. Alternatively, remove the self-built app and install the public APK, then add the widgets again. Uninstalling clears the phone cache and layout.

## Optional Codex usage

For Codex credits, sign in to the Codex CLI on the Mac. The bridge invokes the read-only `account/rateLimits/read` request over local stdio. It looks for `codex` in `~/.local/bin`, `/opt/homebrew/bin`, `/usr/local/bin` and the login agent's PATH. Other widgets work without the CLI.

## Troubleshooting

| Symptom | Try this |
| --- | --- |
| The private link won't open or returns 403 | Check that both devices are connected under the same Tailscale login. Check `tailscale serve status` for HTTPS port 9453. |
| The app says **Offline** | Wake the Mac, open T3 Code, then tap the refresh arrow. If the Mac’s name changed, rerun setup and use **Mac** to switch addresses. |
| The stream stopped after a restart | Tap the T3 mark to reopen the gallery. Check Android’s background restrictions and the **Settings → Automatic refresh** switch. |
| An older widget won't shrink | Remove that home screen widget, then add it again. Some launchers cache the old minimum width. |
| Limits are missing or marked **Saved** | Check the default accounts in T3 Code’s Usage view on the Mac. See [how readings expire](widgets.md#credits-and-limits). |
| GitHub pauses update checks | Wait and try again later. You can still open **Release notes** to view the public release. |
| Android refuses an update | Check the [signing and upgrade notes](#upgrade). |

## Updates and battery

Opening the gallery starts automatic widget refresh by default. Unlocked widgets share one HTTPS event stream. The Mac checks every five seconds, batches timestamp-only changes to at most once a minute and sends a heartbeat every 90 seconds when idle. The phone skips redraws when the visible data and tap targets stay the same.

Turning the screen off closes the stream, stops retries and pauses relative times. Unlocking requests a fresh snapshot. A [connected device foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device) keeps a notification while enabled and can resume after a reboot or app update with a data widget pinned. Android battery restrictions, force-stop, a sleeping Mac or network loss can interrupt it.

For less frequent updates, turn off **Settings → Automatic refresh**. All data widgets share a single network-dependent job scheduled about every 30 minutes. Android can defer it. **New chat** alone requires no widget refresh.

## Privacy

The bridge opens T3’s SQLite database read-only. It listens on `127.0.0.1:17453` and trusts the identity header supplied by Tailscale Serve. **Keep that port local.** The bridge compares the Tailscale login with a hash of the owner’s login. Always use Serve for this endpoint. Keep your Mac’s address, private link and QR code private. The public APK carries no preset machine address.

| Requested by | Data sent to the phone |
| --- | --- |
| Standard feed | Project and thread titles, IDs, timestamps, models, status, activity categories and counts. No chat messages. |
| Usage & credits, Dashboard, Codex credits or the visible gallery | The default Codex credit balance, if available. Usage & credits, Dashboard and the gallery also request usage percentages, window types and times. |
| Pinned Agent | Up to about 24 KiB of assistant text and grouped activity per snapshot. The bridge skips user messages, reasoning, tool arguments, raw output and attachments. |

The app caches the ordinary snapshot in private preferences and keeps Agent text in memory. Replies can quote sensitive material and the launcher can retain the last rendered view. Remove Agent to stop requesting assistant text. The gallery uses a sample reply.

## Remove

To stop the private link and feed and disable startup, run these commands on the Mac where you installed the bridge.

```sh
tailscale serve --https=9453 off
launchctl bootout "gui/$(id -u)/local.kenny.t3widgets"
mv "$HOME/Library/LaunchAgents/local.kenny.t3widgets.plist" "$HOME/Library/Application Support/T3 Widgets/"
```

Uninstall **T3 Widgets** on Android to remove the widgets and cached snapshot. The official app is separate. The Mac’s installation folder and signing key remain on disk.
