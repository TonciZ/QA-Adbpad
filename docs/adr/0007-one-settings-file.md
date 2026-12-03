# 0007. Never lose settings saved in the shared file

Status: accepted

## Decision

All features share one settings file, and an unreadable file loads as all defaults. So unknown keys are ignored, each change reads and writes in one locked step, and the new file is written next to the old one and then swapped in.

## Notes moved from the code

### `core/data/main/kotlin/jp/kaleidot725/adbpad/data/local/SettingFileCreator.kt`

```text
ponytail: without this, one unknown key (config saved by a newer version) makes load()
fall back to an all-default Setting, i.e. every saved path and preference is "forgotten".
```

```text
Changes one part of the settings. Every feature shares this one file, so the
read-change-write has to be a single step or two features saving at the same moment
would silently undo each other.
```

```text
Write next to the file and swap it in, so a reader (or a crash) never sees a
half-written config - that would be read back as "all defaults".
```

### `core/data/main/kotlin/jp/kaleidot725/adbpad/data/repository/SettingRepositoryImpl.kt`

```text
Before the list existed only the last target was remembered - carry it over.
```
