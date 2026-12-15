package dev.rooni.tessera.platform

import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import java.util.Locale

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun systemLanguageCode(): String = Locale.getDefault().language.lowercase()

actual fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

@Composable
actual fun PlatformPredictiveBackHandler(
    enabled: Boolean,
    onProgress: (progress: Float, swipeFromRight: Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    PredictiveBackHandler(enabled = enabled) { progressFlow ->
        try {
            progressFlow.collect { event ->
                onProgress(event.progress, event.swipeEdge == BackEventCompat.EDGE_RIGHT)
            }
            onBack()
        } catch (_: CancellationException) {
            onCancel()
        }
    }
}
