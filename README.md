# T3 Code Widgets

Eleven Android home screen widgets for a T3 Code server on a Mac. The app reads a private Tailscale feed. Tap a thread to open it in the [official T3 Code app](https://play.google.com/store/apps/details?id=com.t3tools.t3code).

<p>
  <img src="app/src/main/res/drawable-xxhdpi/preview_recent.png" width="320" alt="Recent threads showing Running, Needs input, Finished and Approval">
  <img src="app/src/main/res/drawable-xxhdpi/preview_finished.png" width="320" alt="Finished threads with completion times">
</p>

## Install on Android

1. Connect the phone and Mac to Tailscale under the same account. On the Mac, follow the build and setup steps below once.
2. Open the private APK link printed by the setup script on the phone. Install the APK and open **T3 Widgets**. If upgrading, choose **Update** to keep your widgets.
3. Tap **Add** under **Recent threads** for all statuses or **Finished** for completed work. An existing **Recent chats** widget updates in place. If the launcher lacks pinning, hold an empty area of the home screen and choose **Widgets → T3 Widgets**.
4. Connect the official T3 Code app to the same Mac to enable chat actions. Status widgets work independently.

Android 8 or later is required. Android may ask you to allow your browser to install this APK. You can turn that permission back off after installation.

### Live updates

Live starts when you open the gallery. While the phone is unlocked, all widgets share one HTTPS stream to your Mac over Tailscale. The Mac checks T3 every five seconds and sends changes. When only a thread timestamp changes, the Mac sends at most one such update per minute. Idle connections use a heartbeat every 90 seconds. The refresh arrow works on demand.

Turning the screen off closes the stream, stops retries and pauses relative time updates. The last snapshot stays on the home screen. Unlocking requests a fresh snapshot, so changes made while locked appear together. Widgets reuse cached data and skip redraws when their displayed values and tap destinations are unchanged.

Android’s [connected device foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device) lets Live resume on unlock without the six-hour data sync limit. Its notification stays visible while Live is enabled. The service observes the default network passively and uses normal system routing through Tailscale. Live retries after disconnection and can resume after reboot and package updates when a data widget is pinned. Battery restrictions, force-stop, network loss or a sleeping Mac can interrupt updates. Tap the T3 mark to reopen the gallery if needed.

For the lowest update frequency, turn off **Live updates**. All pinned data widgets then share one network-dependent Android job scheduled about every 30 minutes. Android can defer this job to save power. The static **New chat** shortcut needs no background work.

| Widget | Size | What it shows or opens |
| --- | --- | --- |
| Recent threads | 4 × 3 | Latest activity across all statuses. Resize vertically for up to eight threads. |
| Finished threads | 4 × 2 | A checkmark, thread title and time since completion. Resize to show up to five. |
| Workspace | 4 × 4 | Priority requests, active or recent threads, today's results, seven-day trend and New chat |
| Model activity | 4 × 3 | Top models by share of completed runs and median runtime over seven days |
| Overview | 4 × 2 | Running threads, threads waiting for you and completed runs today |
| In progress | 4 × 3 | Active threads, run age, model, tool activity and queued work |
| Needs you | 4 × 3 | Pending approvals, questions, how long they have waited and a review shortcut |
| This week | 4 × 2 | Daily completions for seven days and change from the previous seven |
| Quick actions | 4 × 2 | New chat, latest thread, usage limits and T3 home |
| Resume | 2 × 2 | The latest thread |
| New chat | 1 × 1 | A new T3 Code chat |

**Recent threads** lists each thread once, newest update first. Each row shows its current status and the time since it changed. Narrow widgets hide the time. **Needs input** means T3 is waiting for a response. **Approval** means there's a request to review. Tap any row to open it in T3 Code.

**Finished** lists each thread once, ordered by when its latest run succeeded. It leaves the list as soon as you start a new run or a request needs your attention.

## Build and host on macOS

Install JDK 17, Android SDK 35 with build tools 34.0.0, the macOS command line tools, and the Tailscale CLI. Run T3 Code with its local v2 SQLite store and sign into Tailscale. The bridge uses local port 17453 and Tailscale HTTPS port 9453. Use free ports or adjust the configuration before setup if another service already uses them.

```sh
./build.sh
./bridge/install.sh
```

The build script reads the Mac's Tailscale DNS name at build time. Set `T3_WIDGET_HOST` to override the hostname. Use `JAVA_HOME` and `ANDROID_HOME` to override the default JDK and SDK paths. Each installation generates its own signing key under `~/.android/t3-widgets`. Keep the key private and retain it for updates. The package contains the host address, so keep generated APKs and QR codes out of source control.

The setup script installs a macOS login agent and configures Tailscale Serve. Keep the Mac awake, logged in and online. To update an existing installation, increment the version code and run both commands again.

### Tests

The Android tests use Robolectric with fixture data. They cover rendering, tap destinations, one shared job, reconnects, 25 simulated hours of Live and eight hours of screen-off inactivity. The Python tests check status selection, stream framing, timestamp batching and heartbeat frequency. The default tests run offline once dependencies are cached. To also test connecting and reconnecting to your own Mac, run `T3_TEST_DEVICE=1 ./build.sh :app:testDebugUnitTest --rerun-tasks` after installing the bridge.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
python3 -B bridge/test_feed.py
```

## Privacy and removal

The server binds to loopback. Tailscale Serve authenticates the peer and the bridge checks the account. Keep port 17453 local. The bridge serves the APK and read-only snapshots and an event stream of project and thread titles, IDs, timing, models, activity categories and counts. It excludes prompts, replies, credentials and write operations. Thread titles are visible on the phone's home screen. Day boundaries follow the Mac. Lists exclude deleted or archived chats, side chats and subagents. Completion totals include archived work.

To stop the private link and feed and disable startup on the Mac, run the following commands.

```sh
tailscale serve --https=9453 off
launchctl bootout "gui/$(id -u)/local.kenny.t3widgets"
mv "$HOME/Library/LaunchAgents/local.kenny.t3widgets.plist" "$HOME/Library/Application Support/T3 Widgets/"
```

Uninstall **T3 Widgets** on Android to remove the widgets and cached snapshot. The official app is separate.

The T3 mark comes from T3 Code's mobile widget assets. See the [upstream license](app/src/main/assets/T3-LICENSE.txt).
