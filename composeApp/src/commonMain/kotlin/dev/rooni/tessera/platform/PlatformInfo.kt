package dev.rooni.tessera.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

expect fun currentTimeMillis(): Long
expect fun systemLanguageCode(): String
expect fun supportsDynamicColor(): Boolean

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?

@Composable
expect fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (progress: Float, swipeFromRight: Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
)
