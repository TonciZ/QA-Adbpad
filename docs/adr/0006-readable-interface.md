# 0006. Keep measured contrast and reachable controls

Status: accepted

## Decision

Text keeps at least 4.5:1 and borders, icons and status dots at least 3:1 (WCAG AA) in both themes and in hover or selected states. Many colors therefore have one value per theme, and selected items have an outline because a pale fill is not enough. The command tabs need about 640dp for all labels, so narrower windows show icons only, and a normal mouse wheel scrolls the tab row.

## Notes moved from the code

### `core/domain/main/kotlin/jp/kaleidot725/adbpad/domain/model/setting/AccentColor.kt`

```text
Light-theme colours are used for link text on white and as button backgrounds under white
text. Each keeps at least 4.5:1 (WCAG AA, normal text) in every state, including when a
hover or press layer lightens the button or tints the background behind the text.
```

### `core/view/main/kotlin/jp/kaleidot725/adbpad/ui/common/resource/Color.kt`

```text
Used as the only boundary of dropdown buttons, so it needs 3:1 (WCAG 1.4.11): the outline role
(onSurface at 50%), the same as the text fields next to them, not the faint splitter colour.
```

### `core/view/main/kotlin/jp/kaleidot725/adbpad/ui/common/resource/UserColor.kt`

```text
Fill of a selected or running item. Kept light so 12sp secondary text on it stays above
4.5:1 in every accent; the selection itself is carried by a primary outline (see
clickableBackground), because a fill this pale cannot reach 3:1 against its surroundings.
```

```text
Favourite pin: a pink that keeps 3:1 on cards in their resting, hover and running states.
```

```text
Dark red: 4.5:1 or more on white and on hover/tinted backgrounds
```

```text
Light red: 4.5:1 or more on the dark surface and on hover
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/command/component/CommandItemCard.kt`

```text
The default outline (onSurface at 50%) drops below 3:1 on a hovered or running card.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/command/component/CommandItemList.kt`

```text
The default outline (onSurface at 50%) drops below 3:1 on a hovered or running card.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/command/component/CommandTab.kt`

```text
All eight labels need about 640dp. Below that only the selected tab keeps its label,
so the row fits without scrolling down to very narrow windows.
```

```text
A mouse wheel only scrolls vertically; without this the tabs past the edge
could be reached only with Shift+wheel or a touchpad.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/device/section/DeviceCategorySidebar.kt`

```text
The tinted fill alone is far below 3:1 against the sidebar.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/log/LogScreen.kt`

```text
On the filled chip pick whichever of black/white contrasts more with the fill.
```

```text
One set per theme: no single mid-tone reaches 4.5:1 on both white and the dark surface.
Every colour here is at least 4.8:1 against its theme's log background.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/setting/section/CategorySidebar.kt`

```text
The tinted fill alone is far below 3:1 against the sidebar.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/section/top/component/DeviceStatusDot.kt`

```text
The dot is the only status indicator here, so each colour keeps at least 3:1 against the
toolbar in its theme (WCAG 1.4.11). The bright set used on dark fails on a light toolbar.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/main/MainScreen.kt`

```text
Text on the tinted container: the accent itself is too close to its own tint.
```

```text
Compose's default scrollbar is black at 12% - invisible on the dark theme and barely
there on the light one. onSurface at 50% gives 3:1 or more in both.
```

```text
Material's default highlight (primary at 40%) leaves selected text under 4.5:1 with
the mono accent on the dark theme; 20% keeps it readable in every accent.
```

### `main/kotlin/jp/kaleidot725/adbpad/ui/screen/main/state/MainState.kt`

```text
Open by default: icons alone do not tell a first-time user what each section is.
```
