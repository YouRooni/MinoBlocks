package dev.rooni.tessera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import dev.rooni.tessera.i18n.AppStrings

@Composable
fun HomeScreen(
    bestScore: Int,
    hasActiveGame: Boolean,
    strings: AppStrings,
    onPlayOrContinue: () -> Unit,
    onNewGame: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val gameColors = LocalGameColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        ExpressiveIconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = strings.settingsTitle,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .width(280.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Canvas(modifier = Modifier.size(72.dp)) {
                val gap = size.width * 0.09f
                val cell = (size.width - gap) / 2f
                val outer = cell * 0.30f
                val inner = cell * 0.09f

                drawPath(
                    path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = cell,
                                bottom = cell,
                                topLeftCornerRadius = CornerRadius(outer),
                                topRightCornerRadius = CornerRadius(outer),
                                bottomRightCornerRadius = CornerRadius(inner),
                                bottomLeftCornerRadius = CornerRadius(inner)
                            )
                        )
                        addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = cell + gap,
                                right = cell,
                                bottom = size.height,
                                topLeftCornerRadius = CornerRadius(inner),
                                topRightCornerRadius = CornerRadius(inner),
                                bottomRightCornerRadius = CornerRadius(inner),
                                bottomLeftCornerRadius = CornerRadius(outer)
                            )
                        )
                        addRoundRect(
                            RoundRect(
                                left = cell + gap,
                                top = cell + gap,
                                right = size.width,
                                bottom = size.height,
                                topLeftCornerRadius = CornerRadius(inner),
                                topRightCornerRadius = CornerRadius(outer),
                                bottomRightCornerRadius = CornerRadius(outer),
                                bottomLeftCornerRadius = CornerRadius(inner)
                            )
                        )
                    },
                    color = primaryColor
                )

                val shift = cell * 0.12f
                drawRoundRect(
                    color = secondaryColor,
                    topLeft = Offset(cell + gap + shift, -shift),
                    size = Size(cell, cell),
                    cornerRadius = CornerRadius(outer, outer)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (bestScore > 0) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = strings.bestLabel,
                        tint = gameColors.comboAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = formatScore(bestScore),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(36.dp))

            ExpressiveButton(
                onClick = onPlayOrContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasActiveGame) strings.continueGame else strings.play,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (hasActiveGame) {
                Spacer(Modifier.height(10.dp))
                ExpressiveTonalButton(
                    onClick = onNewGame,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.newGame,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
