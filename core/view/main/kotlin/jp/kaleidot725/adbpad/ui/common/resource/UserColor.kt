package jp.kaleidot725.adbpad.ui.common.resource

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

object UserColor {
    @Composable
    fun getSplitterColor(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5
        return if (isLight) {
            Color(0xFF000000).copy(alpha = 0.12f)
        } else {
            Color(0xFFFFFFFF).copy(alpha = 0.12f)
        }
    }

    @Composable
    fun getFloatingBackgroundColor(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5
        return if (isLight) {
            Color(0xFFE5E5E5)
        } else {
            Color(0xFF2C2C2C)
        }
    }

    @Composable
    fun getContentBackgroundColor(): Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

    @Composable
    fun getFavoriteColor(): Color = if (MaterialTheme.colorScheme.surface.luminance() > 0.5) Color(0xFFC2185B) else Color(0xFFFF80AB)

    @Composable
    fun getDropdownBackgroundColor(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5
        return if (isLight) {
            Light.SURFACE
        } else {
            Dark.SURFACE
        }
    }

    object Light {
        val PRIMARY = Color(0xFF2196F3)
        val PRIMARY_VARIANT = Color(0xFFE3F2FD)
        val ON_PRIMARY = Color(0xFFFFFFFF)
        val SECONDARY = Color(0xFF757575)
        val SECONDARY_VARIANT = Color(0xFFE0E0E0)
        val ON_SECONDARY = Color(0xFFFFFFFF)
        val ERROR = Color(0xFFB71C1C)
        val ON_ERROR = Color(0xFFFFFFFF)
        val BACKGROUND = Color(0xFFFAFAFA)
        val ON_BACKGROUND = Color(0xFF212121)
        val SURFACE = Color(0xFFFFFFFF)
        val ON_SURFACE = Color(0xFF212121)
    }

    object Dark {
        val PRIMARY = Color(0xFF64B5F6)
        val PRIMARY_VARIANT = Color(0xFF1E3A8A)
        val ON_PRIMARY = Color(0xFF000000)
        val SECONDARY = Color(0xFF9E9E9E)
        val SECONDARY_VARIANT = Color(0xFF424242)
        val ON_SECONDARY = Color(0xFFFFFFFF)
        val ERROR = Color(0xFFFF8A80)
        val ON_ERROR = Color(0xFF000000)
        val BACKGROUND = Color(0xFF121212)
        val ON_BACKGROUND = Color(0xFFE0E0E0)
        val SURFACE = Color(0xFF1E1E1E)
        val ON_SURFACE = Color(0xFFE0E0E0)
    }
}
