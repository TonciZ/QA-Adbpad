# 0001. Run the real adb program, bundled with the app

Status: accepted

## Decision

The app ships adb and scrcpy from the official scrcpy release and uses them unless Settings has a path that really exists. To update them, change the version and checksums in build.gradle.kts. Commands go to the real adb program as an argument list, never through a host shell, because the adam library fails silently on some TV devices. All calls share one port (5037 by default, because scrcpy cannot take another). Pipe reads can block forever, so processes are always killed or bounded, log lines go to a file, and the bundled server is stopped on exit because it locks the install folder.

## Notes moved from the code

### `build.gradle.kts`

```text
Bundled adb + scrcpy: both come from the official scrcpy release for the OS being built, which
ships an adb that matches it. They are installed with the app and used whenever Settings has
no custom path, so a new app release is also how the tools get updated.
To update: bump the version and paste the checksums from SHA256SUMS.txt on
https://github.com/Genymobile/scrcpy/releases
```

```text
No scrcpy release for this OS/CPU: the folder stays empty and the app falls back to
the paths in Settings or to `adb` on the PATH.
```

```text
Compose merges <root>/<os>-<arch>/** into the installed app's resources folder.
```

```text
tar keeps the executable bits on adb and scrcpy, which a plain Java copy would drop.
```

```text
Compose copies appResourcesRootDir in these tasks (one for `run`, one per packaged build type).
```

### `core/data/main/kotlin/jp/kaleidot725/adbpad/data/repository/TextCommandRepositoryImpl.kt`

```text
`input` often exits 0 while printing a Java exception, so the output is checked as well.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/command/CustomCommandParser.kt`

```text
Turns what a user typed (or pasted) into argument lists for the adb binary.

Only adb is ever run: the text is tokenized here and handed to the process as an argument
list, never to a host shell, so `&&`, `|` or `>` have no meaning on the PC side.
```

```text
Splits on whitespace, keeping quoted parts together. Both quote styles work because
commands get copied from bash and cmd examples alike. A backslash is literal (Windows
paths) except for `\"` inside double quotes.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/command/TextCommand.kt`

```text
Characters `adb shell input text` cannot type (it only maps printable ASCII).
```

```text
`input text` treats %s as a space and splits on real spaces, and the line runs through the
device shell, so quotes, &, ;, |, $, (, ) etc. must not reach it unescaped.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/setting/BundledTools.kt`

```text
Packaging can drop the executable bit on Linux/macOS; put it back where we are allowed to.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/setting/SdkPath.kt`

```text
ponytail: standard adb server port. scrcpy shells out to `adb` internally with no way
for us to pass a custom port through, so a non-default value here can never fully
propagate - defaulting to what every adb-based tool already assumes with zero config
is what actually makes wireless ADB/scrcpy/screenshots work out of the box.
```

```text
A path copied from another machine (or left behind by an uninstalled SDK) must not break
the app - only a path that really exists counts as a custom adb.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/AdbBinary.kt`

```text
ponytail: every repo that shells out to the real adb binary must agree on the same
server port the app itself configured, or commands silently hit the wrong (or no)
server. One shared builder instead of four places to forget `-P`.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/AdbClientProvider.kt`

```text
Each client owns a Vert.x instance (thread pools) released only by close(); cache and
reuse one per port instead of building a new one on every call.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/CustomCommandRepositoryImpl.kt`

```text
ponytail: the real adb binary, not the adam library - `adb connect`, `adb devices` and
friends are client-side commands, and users paste lines written for the real CLI.
```

```text
No stdin: an interactive command (`adb shell` with no arguments) sees EOF
and exits instead of waiting forever for input nobody can type.
```

```text
A blocking pipe read cannot be cancelled, so it lives on its own daemon
thread and the coroutine side only ever waits on the channel.
```

```text
ponytail: a command that makes adb spawn its server (`start-server`) leaves
the daemon holding our pipe, so EOF may never come - stop waiting for it.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/DeviceHealthRepositoryImpl.kt`

```text
ponytail: real adb binary, not the adam library - a hung device needs a real process
we can kill on timeout, and `adb reboot` needs to reach the daemon below whatever
is frozen at the UI layer.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/LogCaptureRepositoryImpl.kt`

```text
Lines stream straight to this temp file; an in-memory list would grow unbounded.
```

```text
However this ended (device gone, disk full, cancelled), logcat must not be
left running with nobody reading it.
```

```text
Join so the temp file is flushed and closed before anything reads it back.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/ScreenshotCommandRepositoryImpl.kt`

```text
ponytail: shell out to the real adb binary instead of the adam library's reimplementation
of the sync/framebuffer protocol - adam silently no-ops on some OEM (Android TV) daemons
that misreport protocol feature support. `adb exec-out` is what works everywhere.
```

```text
Reading the pipe blocks and ignores coroutine timeouts; ending the process is
what actually unblocks it when a device stops answering.
```

```text
Never leave `adb screencap` running after a failed or abandoned capture.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/adb/StopBundledAdbServerUseCase.kt`

```text
The adb server outlives the app. When it was started from the adb inside the install folder
it keeps those files locked, which blocks the installer on update or uninstall - so stop it.
A server started from the user's own adb (custom path in Settings) is left alone.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/command/ExecuteCustomCommandUseCase.kt`

```text
ponytail: this pane is not a log viewer - keep the tail so a runaway command
(`adb logcat`) cannot grow the text without bound.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/log/LogStateHolder.kt`

```text
ponytail: logcat can emit thousands of lines per second - copying the whole list
for every line froze the UI, so lines are buffered and published a few times a second.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/log/state/LogState.kt`

```text
Unparsed lines (level == null) are always kept so headers/crash dumps don't vanish under a level filter.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/main/MainStateHolder.kt`

```text
Runs at launch and after every settings save. An older check still sitting in its retry
delay must not finish later and overwrite the newer result.
```

```text
ponytail: starting adb can fail once while another adb version (Android Studio,
an older install) is shutting its server down to make room - retry before
bothering the user with an error dialog.
```
