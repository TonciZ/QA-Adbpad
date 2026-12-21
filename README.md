# <img align="center" width="40" alt="" src="main/resources/icon.png"> QA-Adbpad

A desktop app for testing on Android phones, Android TVs and Fire TVs without a terminal. Type the
device's IP address, press Connect, and take screenshots, mirror the screen, capture logs and
change device settings with a click.

adb and scrcpy are built in. There is nothing else to install or configure.

<img width="1456" alt="QA-Adbpad Commands screen in dark theme: one-click switches for device settings, and an Output panel showing two adb commands and their results" src="docs/commands.png" />

## Download

Get the file for your system from the [latest release](https://github.com/TonciZ/QA-Adbpad/releases/latest).

| System                              | File                                   |
| ----------------------------------- | -------------------------------------- |
| Windows                             | `QA-Adbpad-<version>.msi`              |
| macOS, Apple Silicon (M1 and newer) | `QA-Adbpad-<version>-macos-arm64.dmg`  |
| macOS, Intel                        | `QA-Adbpad-<version>-macos-x64.dmg`    |
| Linux, Ubuntu / Debian              | `QA-Adbpad-<version>-linux-x64.deb`    |
| Linux, any other distribution       | `QA-Adbpad-<version>-linux-x64.tar.gz` |

> [!NOTE]
> Development and testing happen on Windows. The macOS and Linux builds are produced
> automatically and have had little real-world use. Please
> [open an issue](https://github.com/TonciZ/QA-Adbpad/issues) if something does not work.

- **macOS:** the app is not signed. The first time, right-click the app and choose **Open**, or
  allow it under System Settings > Privacy & Security.
- **Linux `.tar.gz`:** unpack it and run `QA-Adbpad/bin/QA-Adbpad`.

## Connect a device

- **USB**. Turn on USB debugging, attach a data cable and approve the prompt on the
  device. Choose the USB entry in the top-left device list.
- **Fire TV or Android TV with network debugging**. Enable debugging and connect the TV
  and computer to the same network. Choose **Add device by IP...**, enter the TV's IP,
  and try port **5555** unless the TV shows a different one. You can paste a complete
  address such as `192.168.1.20:5555`. Press **Connect** and approve the prompt on the TV.
  See [Amazon's Fire TV setup guide](https://www.developer.amazon.com/docs/fire-tv/connecting-adb-to-device).
- **Android Wireless debugging**. Open **Pair** and use the IP address, temporary port
  and six-digit code from **Pair device with pairing code**. After pairing, enter the
  connection port from the main Wireless debugging screen and press **Connect**.
  See [Android's wireless ADB guide](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi).
  If a USB device is selected, **Use Wi-Fi IP from USB** can fill in its address.
  This reads the address only. Wireless debugging still needs to be enabled on the device.

### Switch devices and reconnect

Choose a saved address to reconnect and switch once ADB confirms it is ready. The pencil
edits the nickname, address and auto-reconnect setting. **Save** records an address even
when the device is unavailable. Only one address can auto-reconnect at a time.
**Disconnect** turns off automatic retries for that address across restarts.

The app remembers the last device you explicitly selected by its ADB serial. If it goes
away, device controls stay idle until it returns or you select another device. Custom
scripts keep their starting target unless you specify a device or run a successful
`adb connect` in the script. USB and network connections have separate serials, even for
the same phone.

<img width="1456" alt="Device list showing a connected device, a saved device marked 'Saved - click to connect', edit buttons, and 'Add device by IP...'" src="docs/devices.png" />

### TV remote

Open **Remote** beside the device selector. In a narrow window, look for the remote icon.
The separate window follows your selected device and shows its name and serial. Click the
D-pad or use the arrow keys, Enter for OK and Backspace for Back. Escape closes the remote.

Home, Back and Menu send Android key events. Menu behavior depends on the foreground app.
Volume buttons appear when Android reports adjustable volume. Playback controls appear
only for a playing or paused session that advertises the corresponding actions.

**Quick settings** detects TalkBack or VoiceView on the selected device. Its switch changes
only that reader in the Android accessibility services list. The remote checks the saved
setting after a change. Follow any prompts on the device and confirm speech there.
High contrast text and color inversion appear when the device reports a value for them.
The buttons below open supported settings pages, including captions and accessibility.
Use the refresh button after making changes on the device.

### Highlight focus on the TV

Select the device, then open **Remote → Focus → Install helper and start**.
The Focus tab requires Android 8 or later, the bundled QA-Adbpad Focus APK,
and sufficient ADB permissions. The helper is built from `focus-helper/` when
Android SDK platform 35 and build tools 35.0.1 are available at build time.
It reads screen labels and bounds through Android accessibility, with no
internet permission. Only enable it on a device you are authorized to test.

- **Live focus** draws a green outline on the device. It follows accessibility
  focus when available, otherwise D-pad or keyboard focus. Use arrow keys or
  switch to the Remote tab to navigate. Some screens expose no focus target.
  YouTube on Fire TV can report stale coordinates while speech moves on.
  Confirm the spoken item on the device before reporting a focus issue.
- **History** shows up to 80 focus changes for this session. Expand an entry
  to see the element's role, state, labels and screen coordinates.
- **UI tree** and **Scan** show a snapshot. Expand a visible item to preview
  its bounds in amber for 2.5 seconds without activating it. Refresh after
  navigating. Scan flags potential label, role, state and D-pad issues for
  manual review. A clean scan does not establish accessibility.
- **Save accessibility ZIP** adds an annotated screenshot, hierarchy, focus
  details, history and review notes to the usual evidence. Review the ZIP
  before sharing it. Screenshots, logs and UI text can contain private data.
- **Stop highlight**, closing the remote, switching devices or exiting the
  desktop app ends the session and removes a temporary install while connected.
  If ADB drops, the helper disables itself after about 20 seconds without a
  request. Its APK may remain. Remove QA-Adbpad Focus in the device's Apps
  settings if needed.

### QA tools

Open **Remote → QA tools → Check available tools**. The check runs on the selected
device. It briefly samples the display and UI hierarchy and discards the test captures.
Use **Check again** after changing apps, connecting another device, or changing permissions.
Availability depends on the foreground screen, installed apps and device firmware.

- **Capture evidence** creates a ZIP containing a PNG, device and build details, the active
  window and up to 250 recent log entries. **Record screen** saves a silent 720p MP4.
  Press **Stop video** to finish early. Recording ends automatically after two minutes.
  Find both in the app's `evidence` folder, under `%USERPROFILE%\adbpad` on Windows.
  Review files before sharing. Logs can contain sensitive data and protected video may appear black.
- **Inspect focus** reads the currently focused Android UI node. It hides when a service is
  running that UI Automator could interrupt, or the current app exposes no focused node.
  This reports input focus. TalkBack and VoiceView can announce a different element.
- **Record keys** returns to the remote. Use the D-pad, OK, Back, Home or Menu, then
  **Finish recording**. Return to QA tools to replay the sequence on one device or
  choose **Replay on both** with a second connected device. The last nonempty recording
  replaces the previous one. It stores up to 80 accepted presses, with pauses capped at
  five seconds. Check both starting screens before replaying. The same keys can do
  different things on each device.
- **Save snapshot** stores one set of supported screen reader, contrast, inversion,
  text size and animation settings per device and Android user. Save before changing
  text size or motion, then use **Restore** to return to the saved settings.
- **Choose app** lists launchable packages. **Restart app** force-stops the selected
  app and launches it again without clearing its data. Paste a URL or custom URI into
  **Deep link**. **Open link** appears only after Android returns a matching app.
  The receiving app controls the destination. Fire TV YouTube 24.40.r2.v84.0 is
  excluded for channel URLs because it opened Home in live tests. Other handlers
  remain available. App launches and replay dismiss an active screensaver.

## What you can do

- **Screenshots** - one click, saved with the device name. Works on Android TV boxes where many
  tools return empty files.
- **Screen mirroring** (scrcpy) - with Low-end / Mid-range / High-end quality presets and a scanner that finds
  settings that work on devices that freeze with the defaults.
- **Logs** - start, reproduce the problem, stop. Search and filter by level, then save
  everything or only what is shown. The file name includes the device and the time.
- **Device settings** - switches for Wi-Fi, Bluetooth, airplane mode, dark theme, layout bounds
  and more. They show the device's real current state.
- **Send text** - type on the computer instead of with a TV remote.
- **Your own adb commands** - paste one or several lines such as
  `adb shell "grep MemTotal /proc/meminfo"` into the Output box and press Enter. Earlier commands
  are kept in a history.
- **Remote keys** - power, volume, back, home and recents in the toolbar.
- **Device health** - check whether a device is really responding, and restart it.

## Updating

From version 1.6.2 the app checks for a new version when it starts and shows an **Update now**
banner.

- **Windows:** the update installs itself and the app reopens. Windows may ask once for
  permission.
- **macOS:** the new disk image is downloaded and opened. Drag the app to Applications.
- **Linux:** the download page opens.

Versions before 1.6.2 cannot download updates. Install the latest version once by hand.

## Using your own adb or scrcpy

Not needed. If you prefer your own copies, set their paths in **Settings > SDK**. Leave the
fields empty to use the built-in ones.

## For developers

```bash
./gradlew run          # run from source
./gradlew test         # tests
./gradlew ktlintCheck  # code style
./gradlew packageMsi   # Windows installer (packageDmg / packageDeb on macOS / Linux)
```

Releases are built by the **Release** workflow in GitHub Actions. [CHANGES.md](CHANGES.md)
explains what this fork changed from upstream and why.

## Credits and license

QA-Adbpad is a fork of [AdbPad](https://github.com/kaleidot725/adbpad) by
[kaleidot725](https://github.com/kaleidot725), reworked for testing Android TV devices.
It bundles [scrcpy](https://github.com/Genymobile/scrcpy) (Apache License 2.0), which includes
adb from the Android SDK Platform Tools.

MIT License. Copyright (c) 2025 Yusuke Katsuragawa. Modifications copyright (c) 2026 TonciZ.
See [LICENSE](LICENSE).
