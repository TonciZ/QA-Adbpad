# 0002. Keep the extra steps in packaging and self-update

Status: accepted

## Decision

The packaged runtime needs jdk.accessibility (or the app crashes when Windows accessibility tools are on) and java.net.http (or the update check hangs). Missing modules throw Errors, so the update code catches Throwable, and the whole check has a timeout because DNS can hang. Windows cannot replace running files, so a separate script waits for the app to exit, installs to the same folder and reopens it. It uses full system paths, ping instead of timeout, and call before quoted paths. The app exits with exitProcess because a library leaves a thread running.

## Notes moved from the code

### `build.gradle.kts`

```text
ponytail: on Windows machines with an accessibility/screen-reader flag enabled
(Ease of Access), AWT tries to load com.sun.java.accessibility.AccessBridge at
Toolkit init - if this module is missing from the packaged runtime, that throws
an uncaught AWTError and the whole process dies before any window appears,
surfacing as jpackage's generic "Failed to launch JVM" dialog.
```

```text
Check for Updates uses java.net.http.HttpClient - missing from the module list,
HttpClient.newHttpClient() throws NoClassDefFoundError (an Error, uncaught by any
`catch (Exception ...)`), silently killing the check coroutine before it can ever
reset the "checking..." UI state, so the button spins forever.
```

```text
jpackage wants a PNG on Linux; the .ico made the .deb build fall back to a default icon.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/app/ShutdownAppUseCase.kt`

```text
ponytail: Compose Desktop's exitApplication() only tears down windows/composition and
relies on the JVM exiting naturally once every thread is a daemon thread - one of our
networking dependencies (scrcpy-kt pulls in Netty/gRPC/Vert.x) leaves a non-daemon
thread running, so the process never actually dies and keeps holding its full heap.
Force it.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/update/CheckForUpdateUseCase.kt`

```text
ponytail: HttpRequest.timeout() only bounds waiting for the response - DNS resolution
ahead of it runs on a blocking, non-cancellable thread and can hang indefinitely (e.g.
behind a VPN with a broken resolver). Wrap the whole call in a coroutine-level timeout
so the UI's "checking..." spinner can never hang forever.
```

```text
ponytail: catches Throwable, not just Exception - a missing JDK module (see
NoClassDefFoundError note above) throws an Error, which a plain `catch
(Exception)` lets through uncaught, killing this coroutine before the UI's
"checking..." state ever resets.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/update/DownloadAndInstallUpdateUseCase.kt`

```text
ponytail: no lightweight in-place patch mechanism exists for jpackage-built installers -
this downloads the new installer and launches it, then quits so the installer can replace
this app's files without file-lock conflicts. On Windows the installer runs with only a
progress bar and the app is reopened afterwards; on macOS the disk image is opened for the
user to finish; on Linux the release page is opened.
```

```text
The banner and Settings > Updates can both trigger this; two runs would write the
same installer file at once.
```

```text
Start the installer first: if that fails the app carries on untouched. Only
then let go of the bundled adb and scrcpy, which the installer replaces too.
```

```text
ponytail: Throwable, not Exception - a JDK module missing from the packaged
runtime surfaces as an Error and would otherwise leave "Downloading..." up forever.
```

```text
ponytail: GitHub answers a release download with a redirect to its file servers. The
default client does not follow redirects, so every download "failed" with a 302.
```

```text
ponytail: msiexec cannot replace this app's files while it is still running, and it does
not start the app again when it is done. A small script that outlives this process does
the steps in order: wait for us to exit, install with a progress bar only (/passive -
Windows may still ask for permission), note how it went, reopen the app.
```

```text
Keep a custom install folder: without this an upgrade goes back to the default one.
```

```text
ponytail: full paths on purpose. A PATH with Git or MSYS tools in front makes a
bare `find` the Unix one, and the wait below silently stops waiting.
```

```text
`timeout` refuses to run without a console, ping is the classic stand-in.
```

```text
`call` first: when the first thing after `cmd /c` is a quote (a temp path with a
space) and more quoted arguments follow, cmd strips the outer quotes and the path breaks.
```

```text
Windows Installer: 0 = done, 3010 = done, restart needed to finish.
```

```text
One guard for every instance: Koin hands each screen its own use case object.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/setting/SettingStateHolder.kt`

```text
ponytail: on success the use case calls exitProcess(0) itself - this only runs
when the download/launch actually failed.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/main/MainStateHolder.kt`

```text
Once per launch, quietly: no update, no network or a slow answer all just mean no banner.
```

```text
On Windows and macOS a successful start ends the app from inside the use case, so
coming back means it failed - or, on Linux, that the download page was opened and
the banner stays as the way back to it.
```
