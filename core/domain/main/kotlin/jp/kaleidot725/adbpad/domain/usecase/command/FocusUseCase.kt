package jp.kaleidot725.adbpad.domain.usecase.command

import jp.kaleidot725.adbpad.domain.model.command.FocusData
import jp.kaleidot725.adbpad.domain.model.command.FocusNode
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.repository.AdbBinary
import jp.kaleidot725.adbpad.domain.repository.NormalCommandRepository
import jp.kaleidot725.adbpad.domain.repository.SettingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat

class FocusUseCase(
    private val commands: NormalCommandRepository,
    private val settings: SettingRepository,
) {
    data class Support(
        val user: Int,
        val installed: Boolean,
    )

    data class Session(
        val device: Device,
        val support: Support,
        val before: String,
    )

    private val apk by lazy {
        System.getProperty("compose.application.resources.dir")?.let { File(it, "tools/qa-focus.apk") }?.takeIf { it.isFile }
    }
    private val digest by lazy {
        apk?.let { HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(it.readBytes())) }
    }

    private suspend fun shell(
        device: Device,
        command: String,
    ) = withTimeout(12_000) {
        check(device.isReady)
        commands.queryShell(device, command).trim()
    }

    private suspend fun installed(
        device: Device,
        user: Int,
    ): Boolean {
        val result = shell(device, "pm path --user $user $PACKAGE")
        if (result.isBlank() || result == "Error: package $PACKAGE was not found") return false
        val path = result.removePrefix("package:")
        check(path.matches(Regex("""/data/app/[A-Za-z0-9._~=/+-]+/base\.apk""")))
        check(shell(device, "sha256sum '$path'").substringBefore(" ") == digest)
        return true
    }

    private suspend fun read(
        device: Device,
        user: Int,
    ): String {
        val result = shell(device, "settings --user $user get secure enabled_accessibility_services && echo __OK__")
        check(result.endsWith("__OK__"))
        return result.removeSuffix("__OK__").trim().also { check(RemoteSettingsUseCase.parseServices(it) != null) }
    }

    suspend fun probe(device: Device): Support? {
        if (apk == null) return null
        val raw =
            shell(
                device,
                "getprop ro.build.version.sdk; am get-current-user; command -v sha256sum; dumpsys package com.android.shell | grep 'granted=true'",
            )
        val lines = raw.lines()
        if ((lines.firstOrNull()?.toIntOrNull() ?: 0) < 26 || lines.getOrNull(2)?.endsWith("/sha256sum") != true) return null
        val user = lines.getOrNull(1)?.toIntOrNull() ?: return null
        if (!raw.contains("android.permission.DUMP: granted=true") ||
            !raw.contains("android.permission.WRITE_SECURE_SETTINGS: granted=true")
        ) {
            return null
        }
        val present = installed(device, user)
        if (!present &&
            (
                !raw.contains("android.permission.INSTALL_PACKAGES: granted=true") ||
                    !raw.contains("android.permission.DELETE_PACKAGES: granted=true")
            )
        ) {
            return null
        }
        if (services(read(device, user)).any(::ours)) return null
        return Support(user, present)
    }

    private suspend fun install(
        device: Device,
        user: Int,
    ) = withContext(Dispatchers.IO) {
        val process =
            AdbBinary
                .processBuilder(settings, "-s", device.serial, "install", "--user", user.toString(), checkNotNull(apk).absolutePath)
                .redirectErrorStream(true)
                .start()
        try {
            withTimeout(45_000) {
                while (process.isAlive) delay(100)
                check(
                    process.exitValue() == 0 &&
                        process.inputStream
                            .bufferedReader()
                            .readLines()
                            .any { it.trim() == "Success" },
                )
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    suspend fun start(
        device: Device,
        support: Support,
    ): Session {
        check(probe(device) == support)
        val user = support.user
        val session = Session(device, support, read(device, user))
        try {
            if (!support.installed) install(device, user)
            check(installed(device, user))
            val current = read(device, user)
            val value = addService(current)
            check(shell(device, "settings --user $user put secure enabled_accessibility_services '$value'").isBlank())
            for (attempt in 1..16) {
                delay(240)
                val data = sample(device)
                if (data != null && data.attached && data.width > 0 && data.height > 0) return session
            }
            error("Overlay unavailable")
        } catch (e: Exception) {
            withContext(NonCancellable) { stop(session) }
            throw e
        }
    }

    suspend fun stop(session: Session) {
        val (device, support, before) = session
        val user = support.user
        if (!installed(device, user)) return
        val current = read(device, user)
        if (services(current).any(::ours)) {
            val value = removeService(current)
            check(shell(device, "settings --user $user put secure enabled_accessibility_services '$value'").isBlank())
            check(services(read(device, user)).none(::ours))
        }
        if (!support.installed) {
            check(shell(device, "pm uninstall --user $user $PACKAGE").contains("Success"))
            check(!installed(device, user))
        }
        val after = read(device, user)
        if (before.isEmpty() && after == "null") {
            shell(device, "settings --user $user put secure enabled_accessibility_services ''")
        } else if (before == "null" && after.isEmpty()) {
            shell(
                device,
                "content insert --uri content://settings/secure --user $user --bind name:s:enabled_accessibility_services --bind value:n:",
            )
        }
    }

    suspend fun sample(
        device: Device,
        tree: Boolean = false,
        clear: Boolean = false,
        mark: Pair<Int, FocusNode>? = null,
    ): FocusData? {
        val mode =
            when {
                mark != null -> "qa-mark ${mark.first} ${mark.second.signature}"
                tree -> "qa-tree"
                clear -> "qa-clear"
                else -> "qa-live"
            }
        val raw = shell(device, "dumpsys activity service $SERVICE $mode")
        return parse(raw)
    }

    companion object {
        const val PACKAGE = "com.tonciz.adbpad.focus"
        const val SERVICE = "$PACKAGE/.FocusService"
        private val json = Json { ignoreUnknownKeys = true }

        private fun ours(item: String) = item == SERVICE || item == "$PACKAGE/$PACKAGE.FocusService"

        private fun services(raw: String) = checkNotNull(RemoteSettingsUseCase.parseServices(raw))

        internal fun addService(raw: String) = (services(raw).filterNot(::ours) + SERVICE).joinToString(":")

        internal fun removeService(raw: String) = services(raw).filterNot(::ours).joinToString(":")

        internal fun parse(raw: String): FocusData? {
            val prefix = "QA_FOCUS_V1 "
            val line = raw.lineSequence().map { it.trimStart() }.firstOrNull { it.startsWith(prefix) } ?: return null
            return json.decodeFromString(FocusData.serializer(), line.removePrefix(prefix))
        }
    }
}
