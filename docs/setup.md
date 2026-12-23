# Set up T3 Code Widgets

[Home](../README.md) · [Widget gallery](widgets.md) · [Troubleshooting](#troubleshooting) · [Remove](#remove)

The Mac runs T3 Code, builds an APK for your own device and serves a read-only feed. Keep the Mac awake, logged in and online when you want updates.

## Prerequisites

| On the Mac | How to check |
| --- | --- |
| [T3 Code](https://github.com/pingdotgg/t3code) | Start the app once. The bridge expects `statev2.sqlite` and `environment-id` under `~/.t3/userdata/`. |
| [Tailscale](https://tailscale.com/download/mac) and its CLI | Run `tailscale status`. Use a user account with MagicDNS and [Tailscale Serve](https://tailscale.com/kb/1312/serve) available. Use the same account on Android. |
| Command Line Tools | Run `xcode-select --install` if missing. These provide the system Python 3 used by the bridge. No pip packages are needed. |
| [JDK 17](https://adoptium.net/temurin/releases/?version=17) | Run `/usr/libexec/java_home -v 17` or set `JAVA_HOME` to the JDK home. |
| [Android SDK](https://developer.android.com/studio) | In SDK Manager, install **Android SDK Platform 35**. Under **SDK Tools**, select **Show Package Details** and install **Android SDK Build-Tools 34.0.0**. Set `ANDROID_HOME` if the SDK is outside `~/Library/Android/sdk`. |

On **Android 8 or newer**, connect [Tailscale](https://tailscale.com/download/android). For chat shortcuts and thread links, install [T3 Code](https://play.google.com/store/apps/details?id=com.t3tools.t3code) and connect it to the same Mac. Status widgets work independently. Scrolling through Agent history requires Android 12 or newer.

## Build on the Mac

Download the **Mac setup kit** and `SHA256SUMS` from the [latest release](https://github.com/chonghaoooi/t3-code-widgets/releases/latest). Save both to the same folder. To verify the ZIP, run `shasum -a 256 -c SHA256SUMS` there and look for **OK**.

Unzip the kit. In Terminal, type `cd `, drag the extracted folder into Terminal and press Return. Check the prerequisites without installing anything.

```sh
./setup.sh --check
```

Check that ports **17453** on loopback and **9453** on Tailscale are free or already assigned to this bridge. Run `tailscale serve status` before setup if you host other services. The installer configures the HTTPS route on 9453.

```sh
./setup.sh
```

The first build downloads Gradle and Android dependencies. The script runs the Android tests and lint, signs and verifies the APK, then installs a macOS login agent. It publishes the APK and feed to your tailnet through Tailscale Serve. Follow any Tailscale prompts to enable HTTPS. The last line prints your private Android download link.

<details>
<summary>Build and install separately</summary>

```sh
./build.sh
./bridge/install.sh
```

The build detects the Mac’s Tailscale DNS name. To override it, set `T3_WIDGET_HOST` to the hostname alone, without a scheme, path or port. The installer always serves from the local Mac. Running Gradle directly without a configured hostname produces a build with an unusable placeholder address.

The installer copies the Python bridge and APK into `~/Library/Application Support/T3 Widgets/`. It registers `local.kenny.t3widgets` in the current user's LaunchAgents.

</details>

## Install on Android

1. Open the private link on your phone while connected to Tailscale. Allow your browser to install the APK if Android asks. You can revoke that permission afterward.
2. Open **T3 Widgets**. Wait for the gallery to show an update time, then tap **Add** under each widget you want.
3. If your launcher doesn't offer pinning, hold an empty spot on the home screen, choose **Widgets → T3 Widgets** and drag a widget into place. See the [recommended layout](widgets.md).

### Upgrade

Download the new kit on the **same Mac and user account**, run `./setup.sh` from the new folder, then open the private link on Android and choose **Update**. This updates the bridge and keeps pinned widgets in place. Back up the signing key and password in `~/.android/t3-widgets/` securely. Android requires the original signing key to update an existing installation.

For Codex credits, sign in to the Codex CLI on the Mac. The bridge invokes the read-only `account/rateLimits/read` request over local stdio. It looks for `codex` in `~/.local/bin`, `/opt/homebrew/bin`, `/usr/local/bin` and the login agent's PATH. Other widgets work without the CLI.

## Troubleshooting

| Symptom | Try this |
| --- | --- |
| The private link won't open or returns 403 | Check that both devices are connected under the same Tailscale login. Check `tailscale serve status` for HTTPS port 9453. |
| The app says **Offline** | Wake the Mac, open T3 Code, then tap the refresh arrow. If the Mac’s Tailscale name changed, rebuild and update the APK. |
| The stream stopped after a restart | Tap the T3 mark to reopen the gallery. Check Android’s background restrictions and the **Automatic updates** switch. |
| An older widget won't shrink | Remove that home screen widget, then add it again. Some launchers cache the old minimum width. |
| Limits are missing or marked **Saved** | Check the default accounts in T3 Code’s Usage view on the Mac. See [how readings expire](widgets.md#credits-and-limits). |
| Android refuses an update | Check the app version and restore the original signing key before rebuilding. Uninstalling clears pinned widgets and the local cache. |

## Updates and battery

Opening the gallery starts automatic updates by default. Unlocked widgets share one HTTPS event stream. The Mac checks every five seconds, batches timestamp-only changes to at most once a minute and sends a heartbeat every 90 seconds when idle. The phone skips redraws when the visible data and tap targets stay the same.

Turning the screen off closes the stream, stops retries and pauses relative times. Unlocking requests a fresh snapshot. A [connected device foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device) keeps a notification while enabled and can resume after a reboot or app update with a data widget pinned. Android battery restrictions, force-stop, a sleeping Mac or network loss can interrupt it.

For less frequent updates, turn off **Automatic updates**. All data widgets share a single network-dependent job scheduled about every 30 minutes. Android can defer it. **New chat** alone requires no background work.

## Privacy

The bridge opens T3’s SQLite database read-only. It listens on `127.0.0.1:17453` and trusts the identity header supplied by Tailscale Serve. **Keep that port local.** The bridge compares the Tailscale login with a hash of the owner’s login. Always use Serve for this endpoint and keep the APK, URL, QR codes and signing files private.

| Requested by | Data sent to the phone |
| --- | --- |
| Standard feed | Project and thread titles, IDs, timestamps, models, status, activity categories and counts. No chat messages. |
| Dashboard, Codex credits or the visible gallery | The default Codex credit balance, if available. Dashboard and the gallery also request usage percentages, window types and times. |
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
