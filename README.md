# T3 Code Widgets

Eight Android home screen widgets for a T3 Code server on a Mac. The app reads a private Tailscale feed. Tap a thread to open it in the [official T3 Code app](https://play.google.com/store/apps/details?id=com.t3tools.t3code).

<p>
  <img src="app/src/main/res/drawable-xxhdpi/preview_overview.png" width="320" alt="Overview showing example thread counts">
  <img src="app/src/main/res/drawable-xxhdpi/preview_actions.png" width="320" alt="Quick actions for new chat, resume, limits and open T3">
</p>

## Install on Android

1. Connect the phone and Mac to Tailscale under the same account. On the Mac, follow the build and setup steps below once.
2. Open the private APK link printed by the setup script on the phone. Install the APK and open **T3 Widgets**. If upgrading, choose **Update** to keep your widgets.
3. Tap **Add** under any preview. If the launcher lacks pinning, hold an empty area of the home screen and choose **Widgets → T3 Widgets**.
4. Connect the official T3 Code app to the same Mac to enable chat actions. Status widgets work independently.

Android 8 or later is required. Android may ask you to allow your browser to install this APK. You can turn that permission back off after installation.

### Live updates

Opening the gallery starts Live by default. A single foreground service checks for changes every 10 seconds while the phone is awake and unlocked. A blue dot and the time of the last successful sync appear on full-size widgets. Tap the refresh arrow to check immediately. The widgets retain the last snapshot if the Mac goes offline.

Live uses extra battery and network data. Turn it off in the gallery for Android's standard update schedule of about 30 minutes. Android may delay updates or stop the service. [Android 15 and later limit background data sync](https://developer.android.com/develop/background-work/services/fgs/timeout) to six hours per 24 hours. Opening the gallery resets the timer. Tap the T3 logo on a widget to return to the gallery and resume Live.

| Widget | Size | What it shows or opens |
| --- | --- | --- |
| Overview | 4 × 2 | Running threads, threads waiting for you and completed runs today |
| In progress | 4 × 3 | Active threads and queued work |
| Needs you | 4 × 3 | Pending approvals and questions |
| Recent chats | 4 × 3 | Up to three recent threads |
| This week | 4 × 2 | Completed runs over the last seven days, ending today |
| Quick actions | 4 × 2 | New chat, latest thread, usage limits and T3 home |
| Resume | 2 × 2 | The latest thread |
| New chat | 1 × 1 | A new T3 Code chat |

## Build and host on macOS

Install JDK 17, Android SDK 35 with build tools 34.0.0, the macOS command line tools, and the Tailscale CLI. Run T3 Code with its local v2 SQLite store and sign into Tailscale. The bridge uses local port 17453 and Tailscale HTTPS port 9453. Use free ports or adjust the configuration before setup if another service already uses them.

```sh
./build.sh
./bridge/install.sh
```

The build script reads the Mac's Tailscale DNS name at build time. Set `T3_WIDGET_HOST` to override the hostname. Use `JAVA_HOME` and `ANDROID_HOME` to override the default JDK and SDK paths. Each installation generates its own signing key under `~/.android/t3-widgets`. Keep the key private and retain it for updates. The package contains the host address, so keep generated APKs and QR codes out of source control.

The setup script installs a macOS login agent and configures Tailscale Serve. Keep the Mac awake, logged in and online. To update an existing installation, increment the version code and run both commands again.

### Tests

The Android tests use Robolectric with fixture data. They cover the gallery, widget layouts, chat links, Live timing, lock and unlock, and timeout handling. The Python test uses a temporary database. Neither suite needs access to a live T3 server.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
python3 -B bridge/test_feed.py
```

## Privacy and removal

The server binds to loopback. Tailscale Serve authenticates the peer and the bridge checks the account. Keep port 17453 local. The bridge serves the APK and a read-only feed of project and thread titles, IDs, times, states and counts. It excludes prompts, replies, credentials and write operations. Thread titles are visible on the phone's home screen. Day boundaries follow the Mac. Lists exclude deleted or archived chats, side chats and subagents. Completion totals include archived work.

To stop the private link and feed and disable startup on the Mac, run the following commands.

```sh
tailscale serve --https=9453 off
launchctl bootout "gui/$(id -u)/local.kenny.t3widgets"
mv "$HOME/Library/LaunchAgents/local.kenny.t3widgets.plist" "$HOME/Library/Application Support/T3 Widgets/"
```

Uninstall **T3 Widgets** on Android to remove the widgets and cached snapshot. The official app is separate.

The T3 mark comes from T3 Code's mobile widget assets. See the [upstream license](app/src/main/assets/T3-LICENSE.txt).
