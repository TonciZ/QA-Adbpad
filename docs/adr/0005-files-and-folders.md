# 0005. Choose safe file names and folders people can find

Status: accepted

## Decision

Wireless serials contain a colon, which Windows does not allow in file names, so names are cleaned before saving. Screenshot names carry the device label, which can look slightly changed, to avoid a separate metadata file. Missing folders are created at capture time, Linux keeps the old folder if it has data, and logs are saved to Documents in a separate step after stopping. A missing favorites file means defaults, while an empty list means the user removed them all.

## Notes moved from the code

### `core/data/main/kotlin/jp/kaleidot725/adbpad/data/local/DeviceSettingsFileCreator.kt`

```text
ponytail: a wireless-adb serial looks like "192.168.1.227:5555" - the ':' is a legal
adb serial character but an illegal Windows filename character, so `save()` threw
IOException (silently caught, returned false) for every TCP/IP device. The saved
profile/settings never reached disk; every read-back saw defaults instead.
```

### `core/data/main/kotlin/jp/kaleidot725/adbpad/data/local/NormalCommandFavoriteFileCreator.kt`

```text
No file yet means favorites were never touched: seed the default pins and write them, so
the file exists from then on and a user who unpins everything keeps an empty list.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/os/OSContext.kt`

```text
ponytail: Linux used to share the Windows branch (~/adbpad). Keep using that folder
when it already holds data so nobody loses settings; new installs follow XDG.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/repository/ScreenshotCommandRepositoryImpl.kt`

```text
ponytail: create the folder here, not once at startup. On a fresh install the
app's own data folder does not exist yet when this class is built, the old
single-level mkdir() failed silently, and every capture then failed too.
Only when it is missing: first capture after install, or the user deleted it.
```

```text
ponytail: device label is round-tripped through the filename, so a device name with
symbols renders slightly mangled on re-list - acceptable, avoids a sidecar metadata file.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/log/LogScreen.kt`

```text
Saving is its own step: stopping never throws a file dialog at the user, and a
capture can be looked through (and filtered) before deciding what to keep.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/log/LogStateHolder.kt`

```text
ponytail: the old default was the hidden app-data folder, which testers could not find
again. Documents is where people look; fall back to app data when there is none.
```
