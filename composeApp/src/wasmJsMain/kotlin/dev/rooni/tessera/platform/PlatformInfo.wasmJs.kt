package dev.rooni.tessera.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@JsFun("() => Date.now()")
private external fun jsDateNow(): Double

@JsFun("() => (navigator.language || 'en').toLowerCase()")
private external fun jsNavigatorLanguage(): String

actual fun currentTimeMillis(): Long = jsDateNow().toLong()

actual fun systemLanguageCode(): String = jsNavigatorLanguage()

actual fun supportsDynamicColor(): Boolean = false

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (progress: Float, swipeFromRight: Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
}
