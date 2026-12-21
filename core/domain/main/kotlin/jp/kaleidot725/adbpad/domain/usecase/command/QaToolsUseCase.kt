package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.AccessibilitySnapshot
import jp.kaleidot725.adbpad.domain.model.command.DisplaySettings
import jp.kaleidot725.adbpad.domain.model.command.NavigationStep
import jp.kaleidot725.adbpad.domain.model.command.QaCapabilities
import jp.kaleidot725.adbpad.domain.model.command.QaProfile
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import jp.kaleidot725.adbpad.domain.repository.QaProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.URI
import java.security.MessageDigest
import java.util.HexFormat

class QaToolsUseCase(
    private val commands: NormalCommandRepository,
    private val remote: RemoteSettingsUseCase,
    private val keys: ExecuteDeviceControlCommandUseCase,
    val capture: QaCapture,
    val profiles: QaProfileRepository,
) {
    private suspend fun shell(
        device: Device,
        cmd: String,
    ): String {
        check(device.isReady)
        return withTimeout(15_000) { commands.queryShell(device, cmd).trim() }
    }

    private suspend fun optional(test: suspend () -> Boolean) =
        try {
            test()
        } catch (_: TimeoutCancellationException) {
            false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    private suspend fun permissions(device: Device) = shell(device, "dumpsys package com.android.shell | grep 'granted=true'")

    suspend fun identity(device: Device): String {
        val raw = shell(device, "am get-current-user; settings --user current get secure android_id; getprop ro.product.model")
        val lines = raw.lines()
        check(lines.size == 3 && lines[0].toIntOrNull() != null && lines[2].isNotBlank())
        val stable = if (lines[1].matches(Regex("[a-fA-F0-9]{1,16}"))) raw else "${device.serial}\n$raw"
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(stable.toByteArray()))
    }

    suspend fun scan(device: Device): QaCapabilities =
        coroutineScope {
            val id = identity(device)
            val permissions = permissions(device)
            val focus = async { optional { capture.focused(device) != null } }
            val media =
                async {
                    val evidence = optional { capture.evidenceAvailable(device) }
                    evidence to optional { capture.videoAvailable(device) }
                }
            val canChange = permissions.contains("WRITE_SECURE_SETTINGS: granted=true")
            val apps = if (permissions.contains("FORCE_STOP_PACKAGES: granted=true")) launchers(device) else emptyList()
            val display = display(device, permissions)
            val navigation = canNavigate(device, permissions)
            val linkSupport =
                shell(
                    device,
                    "cmd package query-activities --brief --components --user current -a android.intent.action.VIEW -d https://example.com",
                )
            val (evidence, video) = media.await()
            QaCapabilities(
                device.serial,
                id,
                display,
                apps,
                links = linkSupport.contains("No activities found") || component.containsMatchIn(linkSupport),
                evidence = evidence,
                video = video,
                focus = focus.await(),
                navigation = navigation,
                accessibility = canChange && remote.load(device).toggles.isNotEmpty(),
            )
        }

    suspend fun canNavigate(
        device: Device,
        permissions: String = "",
    ): Boolean =
        optional {
            val grants = permissions.ifBlank { this.permissions(device) }
            grants.contains("INJECT_EVENTS: granted=true") && shell(device, "command -v input").endsWith("/input")
        }

    suspend fun isPeer(
        device: Device,
        identity: String,
    ) = optional { canNavigate(device) && this.identity(device) != identity }

    private suspend fun launchers(device: Device): List<String> {
        suspend fun packages(category: String) =
            components(
                shell(
                    device,
                    "cmd package query-activities --brief --components --user current -a android.intent.action.MAIN -c android.intent.category.$category",
                ),
            )
        val home = packages("HOME").map { it.substringBefore('/') }.toSet()
        return (packages("LEANBACK_LAUNCHER") + packages("LAUNCHER"))
            .filterNot { it.substringBefore('/') in home }
            .distinctBy { it.substringBefore('/') }
            .sorted()
    }

    suspend fun resolve(
        device: Device,
        uri: String,
    ): List<String> {
        if (!validLink(uri)) return emptyList()
        val handlers =
            components(
                shell(device, "cmd package query-activities --brief --components --user current -a android.intent.action.VIEW -d '$uri'"),
            )
        if (handlers.none { it.startsWith(FIRE_YOUTUBE) } || !isChannel(uri)) return handlers
        val version = shell(device, "dumpsys package com.amazon.firetv.youtube | grep versionName=")
        return channelHandlers(handlers, version)
    }

    suspend fun launch(
        device: Device,
        target: String,
        uri: String? = null,
    ) {
        val flags =
            if (uri == null) {
                check(target in launchers(device))
                "-S -a android.intent.action.MAIN"
            } else {
                check(target in resolve(device, uri))
                "-a android.intent.action.VIEW -d '$uri'"
            }
        dismissScreenSaver(device)
        val result = shell(device, "am start -W --user current $flags -n '$target'")
        check(result.lineSequence().any { it.trim() == "Status: ok" } && !result.contains("Error:") && !result.contains("Exception"))
    }

    private suspend fun dismissScreenSaver(device: Device) {
        if (shell(device, "dumpsys power | grep -m 1 'mWakefulness='") == "mWakefulness=Dreaming") {
            shell(device, "input keyevent 224")
        }
    }

    private suspend fun display(
        device: Device,
        permissions: String,
    ): DisplaySettings {
        val font = if (permissions.contains("WRITE_SETTINGS: granted=true")) read(device, "system font_scale") else null
        val motion = if (permissions.contains("WRITE_SECURE_SETTINGS: granted=true")) scales.map { read(device, it) } else emptyList()
        return DisplaySettings(font?.takeIf { validScale(it) && it != "null" }, motion.takeIf { validMotion(it) }.orEmpty())
    }

    private suspend fun read(
        device: Device,
        key: String,
    ) = shell(device, "settings --user current get $key")

    private suspend fun write(
        device: Device,
        key: String,
        value: String,
    ) {
        check(validScale(value))
        shell(device, settingCommand(key, value))
        check(read(device, key) == value)
    }

    private suspend fun applyDisplay(
        device: Device,
        target: DisplaySettings,
    ) {
        target.font?.let { check(it != "null" && validScale(it)) }
        check(target.animations.isEmpty() || validMotion(target.animations))
        val values =
            buildMap {
                if (target.font != null) put("system font_scale", target.font)
                putAll(scales.zip(target.animations))
            }
        val original = values.keys.associateWith { read(device, it) }
        check(original.values.all(::validScale))
        val changed = mutableListOf<String>()
        try {
            for ((key, value) in values) {
                if (original[key] == value) continue
                changed += key
                write(device, key, value)
            }
        } catch (e: Exception) {
            withContext(NonCancellable) {
                for (key in changed.asReversed()) runCatching { write(device, key, original.getValue(key)) }
            }
            throw e
        }
    }

    suspend fun font(
        device: Device,
        scale: String,
    ) {
        require(scale in fonts)
        applyDisplay(device, DisplaySettings(font = scale))
    }

    suspend fun motion(
        device: Device,
        caps: QaCapabilities,
        profile: QaProfile,
    ) {
        val actual = scales.map { read(device, it) }
        check(actual == caps.display.animations && validMotion(actual))
        val target =
            if (caps.display.reduced) {
                profile.motionBackup.takeIf(::validMotion) ?: List(3) { "1.0" }
            } else {
                profiles.save(caps.identity, profile.copy(motionBackup = actual))
                List(3) { "0" }
            }
        applyDisplay(device, DisplaySettings(animations = target))
    }

    suspend fun display(device: Device) = display(device, permissions(device))

    suspend fun snapshot(device: Device): AccessibilitySnapshot {
        val settings = remote.load(device)
        return AccessibilitySnapshot(display(device), settings.toggles, settings.reader?.name, System.currentTimeMillis())
    }

    suspend fun restore(
        device: Device,
        saved: AccessibilitySnapshot,
    ) {
        val before = snapshot(device)
        check(compatible(saved, before))
        val settings = remote.load(device)
        val changed = mutableListOf<jp.kaleidot725.adbpad.domain.model.command.AccessibilityToggle>()
        try {
            applyDisplay(device, saved.display)
            for ((toggle, value) in saved.toggles) {
                if (settings.toggles[toggle] == value) continue
                changed += toggle
                check(remote.change(device, settings, toggle, value))
            }
        } catch (e: Exception) {
            withContext(NonCancellable) {
                for (key in changed.asReversed()) runCatching { remote.change(device, settings, key, before.toggles.getValue(key)) }
                runCatching { applyDisplay(device, before.display) }
            }
            throw e
        }
    }

    suspend fun replay(
        devices: List<Device>,
        steps: List<NavigationStep>,
        active: () -> Boolean,
    ) {
        check(devices.size in 1..2 && devices.distinctBy { it.serial }.size == devices.size)
        check(validSteps(steps))
        if (active()) devices.forEach { dismissScreenSaver(it) }
        for (step in steps) {
            delay(step.delayMs)
            check(active())
            coroutineScope {
                devices.map { device -> async { check(keys(device, step.key)) } }.awaitAll()
            }
        }
    }

    companion object {
        private const val FIRE_YOUTUBE = "com.amazon.firetv.youtube/"

        internal fun isChannel(uri: String): Boolean {
            val link = URI(uri)
            if (link.host?.lowercase() !in setOf("www.youtube.com", "youtube.com", "m.youtube.com")) return false
            return link.path.startsWith("/@") || link.path.startsWith("/channel/")
        }

        internal fun channelHandlers(
            handlers: List<String>,
            version: String,
        ) = handlers.filterNot { it.startsWith(FIRE_YOUTUBE) && version.trim() == "versionName=24.40.r2.v84.0" }

        val fonts = listOf("1.0", "1.3", "1.5", "2.0")
        private val scales = listOf("global window_animation_scale", "global transition_animation_scale", "global animator_duration_scale")
        private val component = Regex("""(?m)^[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+$""")

        internal fun components(raw: String) =
            raw
                .lineSequence()
                .map { it.trim() }
                .filter { component.matches(it) }
                .filterNot {
                    it.contains("stub", true) ||
                        it.contains("dummy", true) ||
                        it.contains("ResolverActivity") ||
                        it.startsWith("com.amazon.tv.intentsupport/")
                }.distinct()
                .toList()

        internal fun validLink(value: String): Boolean {
            if (value.length !in 3..2048 || value.any { it == '\'' || it.isWhitespace() || it.isISOControl() }) return false
            val uri = runCatching { URI(value) }.getOrNull() ?: return false
            return uri.isAbsolute && uri.scheme.lowercase() !in setOf("file", "content", "javascript", "data", "intent", "tel", "sms")
        }

        internal fun settingCommand(
            key: String,
            value: String,
        ): String {
            require((key in scales || key == "system font_scale") && validScale(value))
            if (value == "null") {
                require(key in scales)
                return "settings delete $key"
            }
            return "settings --user current put $key $value"
        }

        internal fun validScale(value: String) =
            value == "null" || (value.matches(Regex("""\d+(\.\d+)?""")) && value.toDouble() in 0.0..20.0)

        internal fun validMotion(values: List<String>) = values.size == 3 && values.all(::validScale) && values.any { it != "null" }

        fun validSteps(steps: List<NavigationStep>) =
            steps.size in 1..NavigationStep.LIMIT && steps.all { it.key in NavigationStep.allowed && it.delayMs in 0..5000 }

        internal fun compatible(
            saved: AccessibilitySnapshot,
            now: AccessibilitySnapshot,
        ) = saved.reader == now.reader &&
            now.toggles.keys.containsAll(saved.toggles.keys) &&
            (saved.display.font == null || now.display.font != null) &&
            (saved.display.animations.isEmpty() || now.display.animations.isNotEmpty())
    }
}
