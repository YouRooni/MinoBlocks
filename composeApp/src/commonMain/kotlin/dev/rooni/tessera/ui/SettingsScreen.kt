package dev.rooni.tessera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TonalToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import dev.rooni.tessera.engine.GameSettings
import dev.rooni.tessera.engine.HapticLevel
import dev.rooni.tessera.engine.ThemeMode
import dev.rooni.tessera.i18n.AppLanguage
import dev.rooni.tessera.i18n.AppStrings
import dev.rooni.tessera.platform.supportsDynamicColor
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    settings: GameSettings,
    strings: AppStrings,
    onUpdate: (GameSettings) -> Unit,
    onHapticPreview: (HapticLevel) -> Unit,
    onStepTick: () -> Unit,
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                LargeTopAppBar(
                    title = { Text(strings.settingsTitle) },
                    navigationIcon = {
                        ExpressiveIconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    },
                    windowInsets = WindowInsets.statusBars,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    scrollBehavior = scrollBehavior
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                item {
                    SettingsSection(title = strings.hapticsSection) {
                        ExpressiveConnectedButtonGroup(
                            options = listOf(
                                HapticLevel.OFF to strings.hapticsOff,
                                HapticLevel.NORMAL to strings.hapticsNormal,
                                HapticLevel.RICH to strings.hapticsRich
                            ),
                            selected = settings.hapticLevel,
                            onSelect = { level ->
                                onUpdate(settings.copy(hapticLevel = level))
                                onHapticPreview(level)
                            }
                        )
                    }
                }

                item {
                    val tenths = (settings.dragSensitivity * 10f).roundToInt().coerceIn(10, 20)
                    val formatted = "${tenths / 10}.${tenths % 10}×"
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.sensitivitySection,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = formatted,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Slider(
                            value = settings.dragSensitivity,
                            onValueChange = { raw ->
                                val snapped = (raw * 10f).roundToInt().coerceIn(10, 20) / 10f
                                if (snapped != settings.dragSensitivity) {
                                    onUpdate(settings.copy(dragSensitivity = snapped))
                                    onStepTick()
                                }
                            },
                            valueRange = 1.0f..2.0f,
                            steps = 9,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    SettingsSection(title = strings.themeSection) {
                        ExpressiveConnectedButtonGroup(
                            options = listOf(
                                ThemeMode.SYSTEM to strings.themeSystem,
                                ThemeMode.LIGHT to strings.themeLight,
                                ThemeMode.DARK to strings.themeDark
                            ),
                            selected = settings.themeMode,
                            onSelect = { mode -> onUpdate(settings.copy(themeMode = mode)) }
                        )
                    }
                }

                if (supportsDynamicColor()) {
                    item {
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val corner by animateDpAsState(
                            targetValue = if (pressed) 14.dp else 22.dp,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(corner))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable(interactionSource = interaction, indication = null) {
                                    onUpdate(settings.copy(dynamicColor = !settings.dynamicColor))
                                }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.dynamicColorLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = settings.dynamicColor,
                                onCheckedChange = { onUpdate(settings.copy(dynamicColor = it)) }
                            )
                        }
                    }
                }

                item {
                    SettingsSection(title = strings.languageSection) {
                        val currentLang = AppLanguage.fromCode(settings.languageCode)
                        ConnectedChoiceList(
                            options = AppLanguage.entries.map { lang ->
                                lang to if (lang == AppLanguage.SYSTEM) strings.languageSystem else lang.nativeName
                            },
                            selected = currentLang,
                            onSelect = { lang -> onUpdate(settings.copy(languageCode = lang.code)) }
                        )
                    }
                }

                item {
                    Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp)
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ExpressiveConnectedButtonGroup(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, (value, label) ->
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            TonalToggleButton(
                checked = value == selected,
                onCheckedChange = { checked ->
                    if (checked) onSelect(value)
                },
                shapes = shapes,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun <T> ConnectedChoiceList(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { index, (value, label) ->
            val isSelected = value == selected
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val outer by animateDpAsState(
                targetValue = if (pressed) 12.dp else 22.dp,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
            )
            val inner = 6.dp
            val shape = when {
                options.size == 1 -> RoundedCornerShape(outer)
                index == 0 -> RoundedCornerShape(
                    topStart = outer,
                    topEnd = outer,
                    bottomStart = inner,
                    bottomEnd = inner
                )
                index == options.lastIndex -> RoundedCornerShape(
                    topStart = inner,
                    topEnd = inner,
                    bottomStart = outer,
                    bottomEnd = outer
                )
                else -> RoundedCornerShape(inner)
            }
            val bg by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            val fg by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(bg)
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSelect(value)
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = fg
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
