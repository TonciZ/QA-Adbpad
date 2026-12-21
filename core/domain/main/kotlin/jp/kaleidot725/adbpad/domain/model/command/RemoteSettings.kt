package jp.kaleidot725.adbpad.domain.model.command

enum class ScreenReader(
    val component: String,
) {
    TalkBack("com.google.android.marvin.talkback/.TalkBackService"),
    VoiceView("com.amazon.logan/.LoganAccessibilityService"),
    ;

    fun matches(service: String): Boolean {
        val pkg = component.substringBefore('/')
        return service == component || service == component.replace("/.", "/$pkg.")
    }
}

enum class SettingsPage(
    val androidAction: String,
    val amazonAction: String = androidAction,
) {
    Accessibility("android.settings.ACCESSIBILITY_SETTINGS", "com.amazon.device.settings.action.ACCESSIBILITY"),
    Captions("android.settings.CAPTIONING_SETTINGS", "com.amazon.device.settings.action.ACCESSIBILITY_CLOSED_CAPTION"),
    Network("android.settings.WIFI_SETTINGS"),
    Developer("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),
}

enum class AccessibilityToggle(
    val setting: String,
) {
    ScreenReader("enabled_accessibility_services"),
    HighContrast("high_text_contrast_enabled"),
    Inversion("accessibility_display_inversion_enabled"),
}

data class RemoteSettings(
    val serial: String,
    val reader: ScreenReader?,
    val toggles: Map<AccessibilityToggle, Boolean>,
    val pages: Map<SettingsPage, String>,
)
