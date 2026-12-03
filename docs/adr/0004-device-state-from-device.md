# 0004. Trust what the device reports, not the command result

Status: accepted

## Decision

A command can succeed and change nothing, so a switch is checked on the device and goes back if the setting did not change. Older reads never overwrite a newer flip, and Wi-Fi value 2 means on during airplane mode. adb reports connection failures as text and keeps dropped wireless devices as offline, so these must be disconnected before a new connect. Auto-connect stops after a manual disconnect or removal, polling survives early errors, custom commands work without a selected device, and a changed address moves the saved settings to the new serial.

## Notes moved from the code

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/command/ToggleCommandDef.kt`

```text
2 = Wi-Fi switched on while airplane mode is on.
```

```text
Only a positive mode counts as on; "null", empty or error text is off.
```

```text
Prints "Restrict background status: enabled" or "... disabled" (checked on
Android 9 and 14). "disabled" does not contain "enabled", so this is exact.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/command/ExecuteCustomCommandUseCase.kt`

```text
After `adb connect <ip>` the following lines are meant for that device, even when
another one is currently selected in the app or the device list has not refreshed yet.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/command/CommandStateHolder.kt`

```text
Counts the flips of each switch. A confirmation only reports back while it is still the
latest flip of its switch, so a quick second flip cannot be overruled by the first one.
```

```text
A command can "succeed" and still change nothing - the setting does not exist on this
kind of device (cellular data on a TV stick) or the system refuses it. So the device is
asked what the setting is now. Some settings take a moment to switch (Wi-Fi, Bluetooth),
hence a few tries. If it never reaches the wanted state, the switch goes back to what
the device reports and a plain message says so.
```

```text
The user may have switched device or flipped the same switch again while we waited.
```

```text
Switches flipped while this (slow, one query at a time) read was running keep the value
their own confirmation set; the read's snapshot of them is older.
```

```text
Deliberately not gated on a selected device: `adb connect` is how a device gets there.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/section/top/TopStateHolder.kt`

```text
Cleared when the user explicitly disconnects, so we don't fight them by reconnecting.
```

```text
Adds [target] to the saved list, or - when the dialog is editing an entry - replaces that
entry. A changed IP/port is a new serial as far as adb is concerned, so everything stored
under the old serial (name, scrcpy options, scrcpy profile) moves to the new one.
```

```text
Otherwise auto-connect would keep bringing the removed device back.
```

```text
adb reports failures as text ("failed to connect to ...", "cannot connect to ..."), not exceptions.
```

```text
A stale "offline" entry makes adb answer "already connected" without retrying.
```

```text
ponytail: the first polls can run before the adb server is up (it is started
in parallel at launch). An uncaught failure here used to end this loop for
good, leaving "Not found device" on screen until a manual refresh.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/section/top/component/DropDownDeviceMenu.kt`

```text
adb keeps a dropped wireless device around as "offline"; it needs a reconnect, not a select.
```
