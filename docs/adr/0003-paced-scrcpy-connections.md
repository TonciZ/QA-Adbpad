# 0003. Reset and pace every scrcpy connection

Status: accepted

## Decision

Some Android TV boxes freeze when scrcpy connects right after adb, and old adb tunnels from a killed session can block the next one. This also happens with plain scrcpy. Every launch therefore removes old servers and tunnels, waits for the device to settle and has a time limit. Audio is off by default because it crashes scrcpy on older devices. The profiler tests a real encoder list, steps the bitrate back by one for margin and confirms a second connection before it saves a profile.

## Notes moved from the code

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/device/ScrcpyOptions.kt`

```text
ponytail: default off - audio capture needs Android 11+ and crashes scrcpy outright
on older phones and most Android TV boxes.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/scrcpy/LaunchScrcpyUseCase.kt`

```text
ponytail: this freeze reproduces with plain native scrcpy too (confirmed - not
specific to our app or to profiled devices), so every launch gets the same reset,
every time, regardless of whether a profile exists: kill any leftover on-device
scrcpy-server AND drop any adb reverse/forward tunnels it left behind. A stale
tunnel from a killed session can make the *next* connect's control channel hang
while video is already being pushed - the device looks frozen even though adb
itself stays responsive.
```

```text
ponytail: root-cause fix from raw scrcpy testing - some Android TV SoCs (Amlogic
vendor hw encoder) freeze if scrcpy connects immediately after `adb connect`/app
launch. Pace every connection the same way; use the profile's tuned settle delay
when one exists, otherwise a safe default.
```

```text
ponytail: mirror() is a blocking call with no internal timeout - if the device-side
scrcpy-server never responds (frozen/weak TV box), it hangs forever. Bound it so the
app doesn't appear to hang along with the device, and clean up the stale server after.
```

```text
ponytail: "started" only means the process was spawned. scrcpy reports real
problems (device unauthorized, encoder refused) by exiting a moment later.
```

```text
Only what is already buffered - never blocks on a stream that might stay open.
```

```text
ponytail: scrcpy tunnels its control/video socket via adb reverse (falls back to
forward) - a killed session can leave that tunnel bound to a dead local port, which
then wedges the next session's control channel while video keeps streaming.
```

```text
ponytail: a wedged device can leave any of these shell/reverse/forward calls
hanging forever with no timeout, blocking every launch attempt. Bound them.
```

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/usecase/scrcpy/ProfileDeviceUseCase.kt`

```text
ponytail: root-caused on a real Amlogic Android TV box (see .planning/SCRCPY_AUTO_PROFILER_HANDOVER.md) -
vendor hw h264 encoders can freeze the device on connect unless the connection is paced, and some
SoCs cap out at a lower bitrate than the fixed tiers assume. This scans a misbehaving device once and
derives a working custom profile (encoder + bitrate ceiling + settle delay) instead of asking the user
to hand-tune scrcpy flags.
```

```text
ponytail: back off one notch from the highest surviving step for margin -
"just barely worked once" isn't the same as "reliably works".
```

```text
ponytail: the bug this profiler exists for showed up specifically on a *second*
connect right after closing the first (see .planning handover) - a single successful
probe doesn't prove that. Do one more automated close-then-reopen cycle at the
chosen settings before trusting the profile.
```

```text
ponytail: a killed scrcpy session can leave its adb reverse/forward tunnel bound to
a dead local port, wedging the next session's control channel while video keeps
streaming - confirmed to freeze plain native scrcpy too, not just through this app.
```

```text
ponytail: real `scrcpy --list-encoders` output has no quotes around the encoder name
and trailing tags like "[vendor]" or "(alias for ...)" - confirmed against a real
Amlogic TV box, format assumed from docs alone was wrong (always matched zero lines).
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/section/top/TopStateHolder.kt`

```text
ponytail: keep the specific onProgress message (e.g. "no encoder survived connect")
instead of clobbering it with a generic string - that's the actual diagnostic.
```
