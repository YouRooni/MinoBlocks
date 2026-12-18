package dev.rooni.tessera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rooni.tessera.engine.Bitboard
import dev.rooni.tessera.engine.CellPos
import dev.rooni.tessera.engine.GameSnapshot
import dev.rooni.tessera.engine.PieceDef
import dev.rooni.tessera.i18n.AppStrings
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

data class HoverPreview(
    val piece: PieceDef,
    val colorIndex: Int,
    val row: Int,
    val col: Int,
    val clearedRows: Set<Int>,
    val clearedCols: Set<Int>
)

private class ClearParticle(
    val startX: Float,
    val startY: Float,
    val vx: Float,
    val vy: Float,
    val sizeRatio: Float,
    val rotationSpeed: Float,
    val color: Color,
    var createdNanos: Long,
    val delayNanos: Long,
    val durationNanos: Long
)

private class PopCell(
    val row: Int,
    val col: Int,
    var createdNanos: Long
)

private class CornerTransition(
    val cellIndex: Int,
    val cornerIndex: Int,
    val fromInner: Boolean,
    val toInner: Boolean,
    var createdNanos: Long
)

private class VanishCell(
    val row: Int,
    val col: Int,
    val colorIndex: Int,
    val accentColorIndex: Int,
    val cTop: Boolean,
    val cBottom: Boolean,
    val cLeft: Boolean,
    val cRight: Boolean,
    var createdNanos: Long,
    val delayNanos: Long
)

private class LineFlash(
    val isRow: Boolean,
    val index: Int,
    val color: Color,
    var createdNanos: Long
)

private data class FloatingCallout(
    val id: Long,
    val primaryText: String,
    val secondaryText: String?,
    val accent: Color,
    val containerColor: Color,
    val isBig: Boolean
)

private fun computeBoardCorners(boardColors: IntArray): BooleanArray {
    val corners = BooleanArray(Bitboard.CELLS * 4)
    for (r in 0 until Bitboard.SIZE) {
        for (c in 0 until Bitboard.SIZE) {
            val idx = r * Bitboard.SIZE + c
            val color = boardColors[idx]
            if (color == 0) continue
            val top = r > 0 && boardColors[(r - 1) * Bitboard.SIZE + c] == color
            val bottom = r < Bitboard.SIZE - 1 && boardColors[(r + 1) * Bitboard.SIZE + c] == color
            val left = c > 0 && boardColors[r * Bitboard.SIZE + (c - 1)] == color
            val right = c < Bitboard.SIZE - 1 && boardColors[r * Bitboard.SIZE + (c + 1)] == color
            val base = idx * 4
            corners[base] = top || left
            corners[base + 1] = top || right
            corners[base + 2] = bottom || right
            corners[base + 3] = bottom || left
        }
    }
    return corners
}

@Composable
fun BoardCanvas(
    snapshot: GameSnapshot,
    hoverPreview: HoverPreview?,
    sweepVersion: Long,
    sweepBoardColors: IntArray?,
    strings: AppStrings,
    onBoardBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val gameColors = LocalGameColors.current
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val onTertiaryContainer = MaterialTheme.colorScheme.onTertiaryContainer
    val mutedColor = MaterialTheme.colorScheme.surfaceContainerHighest

    val particles = remember { mutableStateListOf<ClearParticle>() }
    val popCells = remember { mutableStateListOf<PopCell>() }
    val cornerTransitions = remember { mutableStateListOf<CornerTransition>() }
    val vanishCells = remember { mutableStateListOf<VanishCell>() }
    val lineFlashes = remember { mutableStateListOf<LineFlash>() }
    val callouts = remember { mutableStateListOf<FloatingCallout>() }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var lastHandledEventVersion by remember { mutableLongStateOf(snapshot.eventVersion) }
    var lastHandledSweepVersion by remember { mutableLongStateOf(sweepVersion) }
    val prevColorsRef = remember { snapshot.boardColors.copyOf() }
    val prevCornersRef = remember { computeBoardCorners(snapshot.boardColors) }
    val shakeX = remember { Animatable(0f) }
    val shakeY = remember { Animatable(0f) }
    val gameOverWave = remember { Animatable(0f) }
    val borderPulse = remember { Animatable(0.88f) }
    val cellPath = remember { Path() }

    val hasPreviewClears = hoverPreview != null &&
        (hoverPreview.clearedRows.isNotEmpty() || hoverPreview.clearedCols.isNotEmpty())

    LaunchedEffect(hasPreviewClears) {
        if (hasPreviewClears) {
            while (true) {
                borderPulse.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
                borderPulse.animateTo(0.70f, tween(460, easing = FastOutSlowInEasing))
            }
        } else {
            borderPulse.snapTo(0.88f)
        }
    }

    if (sweepVersion != lastHandledSweepVersion) {
        lastHandledSweepVersion = sweepVersion
        popCells.clear()
        cornerTransitions.clear()
        lineFlashes.clear()
        callouts.clear()
        if (sweepBoardColors != null) {
            for (r in 0 until Bitboard.SIZE) {
                for (c in 0 until Bitboard.SIZE) {
                    val colorIdx = sweepBoardColors[r * Bitboard.SIZE + c]
                    if (colorIdx != 0) {
                        val delayNanos = ((7 - r + c) * 18_000_000L)
                        val cTop = r > 0 && sweepBoardColors[(r - 1) * Bitboard.SIZE + c] == colorIdx
                        val cBottom = r < Bitboard.SIZE - 1 && sweepBoardColors[(r + 1) * Bitboard.SIZE + c] == colorIdx
                        val cLeft = c > 0 && sweepBoardColors[r * Bitboard.SIZE + (c - 1)] == colorIdx
                        val cRight = c < Bitboard.SIZE - 1 && sweepBoardColors[r * Bitboard.SIZE + (c + 1)] == colorIdx
                        vanishCells.add(
                            VanishCell(r, c, colorIdx, colorIdx, cTop, cBottom, cLeft, cRight, 0L, delayNanos)
                        )
                        val swatch = gameColors.blocks[(colorIdx - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                        for (i in 0 until 2) {
                            val angle = ((r * 29 + c * 43 + i * 111) % 360) * (PI / 180.0)
                            particles.add(
                                ClearParticle(
                                    startX = (c + 0.5f) / Bitboard.SIZE,
                                    startY = (r + 0.5f) / Bitboard.SIZE,
                                    vx = (cos(angle) * 0.45f).toFloat(),
                                    vy = (sin(angle) * 0.45f - 0.15f).toFloat(),
                                    sizeRatio = 0.20f,
                                    rotationSpeed = if (i % 2 == 0) 200f else -200f,
                                    color = swatch.fill,
                                    createdNanos = 0L,
                                    delayNanos = delayNanos,
                                    durationNanos = 420_000_000L
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    if (snapshot.eventVersion != lastHandledEventVersion) {
        lastHandledEventVersion = snapshot.eventVersion
        val nextCorners = computeBoardCorners(snapshot.boardColors)
        val event = snapshot.lastEvent

        if (event != null) {
            val placedSet = event.placedCells.toHashSet()
            event.placedCells.forEach { pos ->
                popCells.add(PopCell(pos.row, pos.col, 0L))
            }

            for (i in 0 until Bitboard.CELLS) {
                val currColor = snapshot.boardColors[i]
                if (currColor == 0) continue
                val pos = CellPos(i / Bitboard.SIZE, i % Bitboard.SIZE)
                val wasAlreadyPresent = prevColorsRef[i] == currColor
                val base = i * 4
                if (wasAlreadyPresent) {
                    for (ci in 0 until 4) {
                        val wasInner = prevCornersRef[base + ci]
                        val nowInner = nextCorners[base + ci]
                        if (wasInner != nowInner) {
                            cornerTransitions.removeAll { it.cellIndex == i && it.cornerIndex == ci }
                            cornerTransitions.add(CornerTransition(i, ci, wasInner, nowInner, 0L))
                        }
                    }
                } else if (pos in placedSet) {
                    val pTop = CellPos(pos.row - 1, pos.col) in placedSet
                    val pBottom = CellPos(pos.row + 1, pos.col) in placedSet
                    val pLeft = CellPos(pos.row, pos.col - 1) in placedSet
                    val pRight = CellPos(pos.row, pos.col + 1) in placedSet
                    val pieceCorners = booleanArrayOf(
                        pTop || pLeft,
                        pTop || pRight,
                        pBottom || pRight,
                        pBottom || pLeft
                    )
                    for (ci in 0 until 4) {
                        val wasInner = pieceCorners[ci]
                        val nowInner = nextCorners[base + ci]
                        if (wasInner != nowInner) {
                            cornerTransitions.removeAll { it.cellIndex == i && it.cornerIndex == ci }
                            cornerTransitions.add(CornerTransition(i, ci, wasInner, nowInner, 0L))
                        }
                    }
                }
            }

            if (event.clearedCells.isNotEmpty()) {
                val preClearBoard = snapshot.boardColors.copyOf()
                event.clearedColors.forEach { (pos, colorIdx) ->
                    preClearBoard[pos.row * Bitboard.SIZE + pos.col] = colorIdx
                }

                val lines = event.clearedRows.size + event.clearedCols.size
                val accentSwatch = gameColors.blocks[(event.placedColorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                val flashColor = accentSwatch.glow

                event.clearedRows.forEach { r ->
                    lineFlashes.add(LineFlash(true, r, flashColor, 0L))
                }
                event.clearedCols.forEach { c ->
                    lineFlashes.add(LineFlash(false, c, flashColor, 0L))
                }

                event.clearedCells.forEach { pos ->
                    val colorIdx = event.clearedColors[pos] ?: event.placedColorIndex
                    val cTop = pos.row > 0 && preClearBoard[(pos.row - 1) * Bitboard.SIZE + pos.col] == colorIdx
                    val cBottom = pos.row < Bitboard.SIZE - 1 && preClearBoard[(pos.row + 1) * Bitboard.SIZE + pos.col] == colorIdx
                    val cLeft = pos.col > 0 && preClearBoard[pos.row * Bitboard.SIZE + (pos.col - 1)] == colorIdx
                    val cRight = pos.col < Bitboard.SIZE - 1 && preClearBoard[pos.row * Bitboard.SIZE + (pos.col + 1)] == colorIdx

                    val dist = hypot(pos.row - event.centerRow, pos.col - event.centerCol)
                    val delayNanos = (dist * 18_000_000L).toLong().coerceAtMost(120_000_000L)
                    vanishCells.add(
                        VanishCell(
                            row = pos.row,
                            col = pos.col,
                            colorIndex = colorIdx,
                            accentColorIndex = event.placedColorIndex,
                            cTop = cTop,
                            cBottom = cBottom,
                            cLeft = cLeft,
                            cRight = cRight,
                            createdNanos = 0L,
                            delayNanos = delayNanos
                        )
                    )

                    val swatch = gameColors.blocks[(colorIdx - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                    val blendedParticleColor = lerp(swatch.fill, accentSwatch.fill, 0.50f)
                    val count = when {
                        event.isFullClear || event.monoClearCount > 0 -> 8
                        lines >= 2 -> 6
                        else -> 5
                    }
                    for (i in 0 until count) {
                        val angle = ((pos.row * 17 + pos.col * 31 + i * 73) % 360) * (PI / 180.0)
                        val speed = 0.55f + ((pos.row + pos.col + i * 5) % 6) * 0.16f
                        particles.add(
                            ClearParticle(
                                startX = (pos.col + 0.5f) / Bitboard.SIZE,
                                startY = (pos.row + 0.5f) / Bitboard.SIZE,
                                vx = (cos(angle) * speed).toFloat(),
                                vy = (sin(angle) * speed - 0.24f).toFloat(),
                                sizeRatio = 0.22f + (i % 3) * 0.09f,
                                rotationSpeed = if (i % 2 == 0) 240f else -240f,
                                color = if (i % 3 == 0) accentSwatch.glow else blendedParticleColor,
                                createdNanos = 0L,
                                delayNanos = delayNanos + 60_000_000L,
                                durationNanos = 540_000_000L
                            )
                        )
                    }
                }

                val word = when {
                    event.isFullClear -> strings.fullClearBanner
                    event.monoClearCount > 0 -> strings.monoClearBanner
                    lines >= 2 -> strings.awesomeWords[(lines - 2).coerceIn(0, strings.awesomeWords.lastIndex)]
                    event.comboAfter >= 2 -> "${strings.comboLabel} ×${event.comboAfter}"
                    else -> null
                }

                callouts.add(
                    FloatingCallout(
                        id = snapshot.eventVersion,
                        primaryText = "+${event.pointsGained}",
                        secondaryText = word,
                        accent = if (event.isFullClear || event.monoClearCount > 0 || lines >= 2) {
                            onTertiaryContainer
                        } else {
                            onSecondaryContainer
                        },
                        containerColor = if (event.isFullClear || event.monoClearCount > 0 || lines >= 2) {
                            tertiaryContainer
                        } else {
                            secondaryContainer
                        },
                        isBig = event.isFullClear || event.monoClearCount > 0 || lines >= 2 || event.comboAfter >= 3
                    )
                )
            }
        }

        snapshot.boardColors.copyInto(prevColorsRef)
        nextCorners.copyInto(prevCornersRef)
    }

    LaunchedEffect(snapshot.isGameOver) {
        if (snapshot.isGameOver) {
            gameOverWave.snapTo(0f)
            gameOverWave.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        } else {
            gameOverWave.snapTo(0f)
        }
    }

    LaunchedEffect(snapshot.eventVersion) {
        val event = snapshot.lastEvent ?: return@LaunchedEffect
        if (event.clearedCells.isEmpty()) return@LaunchedEffect
        val lines = event.clearedRows.size + event.clearedCols.size
        val amp = when {
            event.isFullClear -> 14f
            event.monoClearCount > 0 || lines >= 3 -> 11f
            lines == 2 -> 8f
            else -> 4.5f
        }
        launch {
            shakeX.snapTo(amp)
            shakeX.animateTo(0f, spring(dampingRatio = 0.26f, stiffness = 780f))
        }
        launch {
            shakeY.snapTo(-amp * 0.72f)
            shakeY.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = 740f))
        }
    }

    val hasActiveAnimations = particles.isNotEmpty() ||
        popCells.isNotEmpty() ||
        cornerTransitions.isNotEmpty() ||
        vanishCells.isNotEmpty() ||
        lineFlashes.isNotEmpty()

    LaunchedEffect(hasActiveAnimations) {
        while (
            particles.isNotEmpty() ||
            popCells.isNotEmpty() ||
            cornerTransitions.isNotEmpty() ||
            vanishCells.isNotEmpty() ||
            lineFlashes.isNotEmpty()
        ) {
            val now = withFrameNanos { it }
            particles.forEach { if (it.createdNanos == 0L) it.createdNanos = now }
            popCells.forEach { if (it.createdNanos == 0L) it.createdNanos = now }
            cornerTransitions.forEach { if (it.createdNanos == 0L) it.createdNanos = now }
            vanishCells.forEach { if (it.createdNanos == 0L) it.createdNanos = now }
            lineFlashes.forEach { if (it.createdNanos == 0L) it.createdNanos = now }
            frameNanos = now
            particles.removeAll { it.createdNanos != 0L && now - it.createdNanos >= it.delayNanos + it.durationNanos }
            popCells.removeAll { it.createdNanos != 0L && now - it.createdNanos >= 190_000_000L }
            cornerTransitions.removeAll { it.createdNanos != 0L && now - it.createdNanos >= 210_000_000L }
            vanishCells.removeAll { it.createdNanos != 0L && now - it.createdNanos >= it.delayNanos + 310_000_000L }
            lineFlashes.removeAll { it.createdNanos != 0L && now - it.createdNanos >= 340_000_000L }
        }
    }

    Box(
        modifier = modifier
            .offset { IntOffset(shakeX.value.roundToInt(), shakeY.value.roundToInt()) }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    onBoardBoundsChanged(coords.boundsInRoot())
                }
        ) {
            val now = frameNanos
            val boardPadding = size.width * 0.028f
            val innerSize = size.width - boardPadding * 2f
            val cellGap = innerSize * 0.015f
            val cellSize = (innerSize - cellGap * (Bitboard.SIZE - 1)) / Bitboard.SIZE
            val cellOuterRadius = cellSize * 0.30f
            val cellInnerRadius = cellSize * 0.08f
            val boardOuterRadius = boardPadding + cellOuterRadius
            val borderStroke = 1.5.dp.toPx()

            drawRoundRect(
                color = gameColors.boardSurface,
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(boardOuterRadius, boardOuterRadius)
            )
            drawRoundRect(
                color = gameColors.boardBorder,
                topLeft = Offset(borderStroke / 2f, borderStroke / 2f),
                size = Size(size.width - borderStroke, size.height - borderStroke),
                cornerRadius = CornerRadius(boardOuterRadius - borderStroke / 2f, boardOuterRadius - borderStroke / 2f),
                style = Stroke(width = borderStroke)
            )

            val previewSwatch = hoverPreview?.let {
                gameColors.blocks[(it.colorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
            }
            val previewCellSet = hoverPreview?.let { hp ->
                hp.piece.cells.map { CellPos(hp.row + it.row, hp.col + it.col) }.toSet()
            } ?: emptySet()

            fun resolveCornerRadius(cellIdx: Int, cornerIdx: Int, isConnected: Boolean): Float {
                val tr = cornerTransitions.lastOrNull { it.cellIndex == cellIdx && it.cornerIndex == cornerIdx }
                if (tr != null) {
                    val elapsed = if (tr.createdNanos == 0L) 0L else (now - tr.createdNanos).coerceAtLeast(0L)
                    val t = (elapsed / 210_000_000f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - t) * (1f - t)
                    val startR = if (tr.fromInner) cellInnerRadius else cellOuterRadius
                    val endR = if (tr.toInner) cellInnerRadius else cellOuterRadius
                    return startR + (endR - startR) * eased
                }
                return if (isConnected) cellInnerRadius else cellOuterRadius
            }

            for (r in 0 until Bitboard.SIZE) {
                for (c in 0 until Bitboard.SIZE) {
                    val idx = r * Bitboard.SIZE + c
                    val left = boardPadding + c * (cellSize + cellGap)
                    val top = boardPadding + r * (cellSize + cellGap)
                    val colorIdx = snapshot.boardColors[idx]

                    drawRoundRect(
                        color = gameColors.emptyCell,
                        topLeft = Offset(left, top),
                        size = Size(cellSize, cellSize),
                        cornerRadius = CornerRadius(cellOuterRadius * 0.85f, cellOuterRadius * 0.85f)
                    )

                    if (colorIdx != 0) {
                        val willClear = hoverPreview != null &&
                            (r in hoverPreview.clearedRows || c in hoverPreview.clearedCols)
                        val baseSwatch = gameColors.blocks[(colorIdx - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                        val goProgress = ((gameOverWave.value * 1.45f) - (r / 8f) * 0.45f).coerceIn(0f, 1f)
                        val mutedSwatch = if (goProgress > 0f) {
                            BlockSwatch(
                                fill = lerp(baseSwatch.fill, mutedColor, goProgress * 0.72f),
                                border = lerp(baseSwatch.border, mutedColor, goProgress * 0.72f),
                                glow = baseSwatch.glow
                            )
                        } else {
                            baseSwatch
                        }
                        val swatch = if (willClear && previewSwatch != null) {
                            BlockSwatch(
                                fill = lerp(mutedSwatch.fill, previewSwatch.fill, 0.56f),
                                border = previewSwatch.glow,
                                glow = previewSwatch.glow
                            )
                        } else {
                            mutedSwatch
                        }

                        val connectTop = r > 0 && snapshot.boardColors[(r - 1) * Bitboard.SIZE + c] == colorIdx
                        val connectBottom = r < Bitboard.SIZE - 1 && snapshot.boardColors[(r + 1) * Bitboard.SIZE + c] == colorIdx
                        val connectLeft = c > 0 && snapshot.boardColors[r * Bitboard.SIZE + (c - 1)] == colorIdx
                        val connectRight = c < Bitboard.SIZE - 1 && snapshot.boardColors[r * Bitboard.SIZE + (c + 1)] == colorIdx

                        val tl = resolveCornerRadius(idx, 0, connectTop || connectLeft)
                        val tr = resolveCornerRadius(idx, 1, connectTop || connectRight)
                        val br = resolveCornerRadius(idx, 2, connectBottom || connectRight)
                        val bl = resolveCornerRadius(idx, 3, connectBottom || connectLeft)

                        val pop = popCells.lastOrNull { it.row == r && it.col == c }
                        val scale = if (pop != null) {
                            val elapsed = if (pop.createdNanos == 0L) 0L else (now - pop.createdNanos).coerceAtLeast(0L)
                            val t = (elapsed / 180_000_000f).coerceIn(0f, 1f)
                            1f - sin(t * PI).toFloat() * 0.055f
                        } else {
                            1f
                        }

                        drawBlockWithRadii(
                            path = cellPath,
                            left = left,
                            top = top,
                            cellSize = cellSize,
                            tl = tl,
                            tr = tr,
                            br = br,
                            bl = bl,
                            swatch = swatch,
                            scale = scale,
                            alpha = 1f,
                            highlightBorder = willClear,
                            borderAlpha = if (willClear) borderPulse.value else 1f
                        )
                    }
                }
            }

            if (hoverPreview != null && previewSwatch != null) {
                for (cell in hoverPreview.piece.cells) {
                    val r = hoverPreview.row + cell.row
                    val c = hoverPreview.col + cell.col
                    val left = boardPadding + c * (cellSize + cellGap)
                    val top = boardPadding + r * (cellSize + cellGap)
                    val willClear = r in hoverPreview.clearedRows || c in hoverPreview.clearedCols

                    val connectTop = CellPos(r - 1, c) in previewCellSet
                    val connectBottom = CellPos(r + 1, c) in previewCellSet
                    val connectLeft = CellPos(r, c - 1) in previewCellSet
                    val connectRight = CellPos(r, c + 1) in previewCellSet

                    drawConnectedBlock(
                        path = cellPath,
                        left = left,
                        top = top,
                        cellSize = cellSize,
                        outerRadius = cellOuterRadius,
                        innerRadius = cellInnerRadius,
                        swatch = previewSwatch,
                        connectTop = connectTop,
                        connectBottom = connectBottom,
                        connectLeft = connectLeft,
                        connectRight = connectRight,
                        scale = 0.96f,
                        alpha = if (willClear) 0.56f else 0.36f,
                        highlightBorder = willClear,
                        borderAlpha = borderPulse.value
                    )
                }
            }

            lineFlashes.forEach { flash ->
                val elapsed = if (flash.createdNanos == 0L) 0L else (now - flash.createdNanos).coerceAtLeast(0L)
                val t = (elapsed / 340_000_000f).coerceIn(0f, 1f)
                val alpha = (1f - t) * (1f - t) * 0.36f
                if (alpha > 0.01f) {
                    val rectTopLeft = if (flash.isRow) {
                        Offset(boardPadding, boardPadding + flash.index * (cellSize + cellGap))
                    } else {
                        Offset(boardPadding + flash.index * (cellSize + cellGap), boardPadding)
                    }
                    val rectSize = if (flash.isRow) {
                        Size(innerSize, cellSize)
                    } else {
                        Size(cellSize, innerSize)
                    }
                    drawRoundRect(
                        color = flash.color.copy(alpha = alpha),
                        topLeft = rectTopLeft,
                        size = rectSize,
                        cornerRadius = CornerRadius(cellOuterRadius, cellOuterRadius)
                    )
                }
            }

            vanishCells.forEach { cell ->
                val rawElapsed = if (cell.createdNanos == 0L) {
                    -cell.delayNanos
                } else {
                    now - cell.createdNanos - cell.delayNanos
                }
                val left = boardPadding + cell.col * (cellSize + cellGap)
                val top = boardPadding + cell.row * (cellSize + cellGap)
                val baseSwatch = gameColors.blocks[(cell.colorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                val accentSwatch = gameColors.blocks[(cell.accentColorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
                val startBlended = BlockSwatch(
                    fill = lerp(baseSwatch.fill, accentSwatch.fill, 0.56f),
                    border = accentSwatch.glow,
                    glow = accentSwatch.glow
                )

                val baseTL = if (cell.cTop || cell.cLeft) cellInnerRadius else cellOuterRadius
                val baseTR = if (cell.cTop || cell.cRight) cellInnerRadius else cellOuterRadius
                val baseBR = if (cell.cBottom || cell.cRight) cellInnerRadius else cellOuterRadius
                val baseBL = if (cell.cBottom || cell.cLeft) cellInnerRadius else cellOuterRadius

                if (rawElapsed <= 0L) {
                    drawBlockWithRadii(
                        path = cellPath,
                        left = left,
                        top = top,
                        cellSize = cellSize,
                        tl = baseTL,
                        tr = baseTR,
                        br = baseBR,
                        bl = baseBL,
                        swatch = startBlended,
                        scale = 1.0f,
                        alpha = 1f,
                        highlightBorder = true,
                        borderAlpha = 0.88f
                    )
                } else {
                    val t = (rawElapsed / 310_000_000f).coerceIn(0f, 1f)
                    if (t < 1f) {
                        val popScale = if (t < 0.28f) {
                            1f + (t / 0.28f) * 0.12f
                        } else {
                            val k = (t - 0.28f) / 0.72f
                            1.12f * (1f - k * k)
                        }
                        val flashFactor = if (t < 0.28f) {
                            (t / 0.28f) * 0.48f
                        } else {
                            ((1f - (t - 0.28f) / 0.35f).coerceIn(0f, 1f)) * 0.48f
                        }
                        val animSwatch = BlockSwatch(
                            fill = lerp(startBlended.fill, Color.White, flashFactor),
                            border = startBlended.glow,
                            glow = startBlended.glow
                        )
                        val roundT = (t / 0.40f).coerceIn(0f, 1f)
                        val tl = baseTL + (cellOuterRadius - baseTL) * roundT
                        val tr = baseTR + (cellOuterRadius - baseTR) * roundT
                        val br = baseBR + (cellOuterRadius - baseBR) * roundT
                        val bl = baseBL + (cellOuterRadius - baseBL) * roundT
                        val bAlpha = (0.88f * (1f - (t / 0.55f).coerceIn(0f, 1f)))
                        val cellAlpha = if (t < 0.82f) 1f else ((1f - t) / 0.18f).coerceIn(0f, 1f)
                        val center = Offset(left + cellSize / 2f, top + cellSize / 2f)
                        withTransform({
                            rotate(degrees = t * 14f, pivot = center)
                        }) {
                            drawBlockWithRadii(
                                path = cellPath,
                                left = left,
                                top = top,
                                cellSize = cellSize,
                                tl = tl,
                                tr = tr,
                                br = br,
                                bl = bl,
                                swatch = animSwatch,
                                scale = popScale.coerceAtLeast(0.01f),
                                alpha = cellAlpha,
                                highlightBorder = bAlpha > 0.03f,
                                borderAlpha = bAlpha
                            )
                        }
                    }
                }
            }

            particles.forEach { p ->
                if (p.createdNanos != 0L) {
                    val raw = now - p.createdNanos - p.delayNanos
                    if (raw >= 0L) {
                        val t = (raw.toFloat() / p.durationNanos.toFloat()).coerceIn(0f, 1f)
                        val eased = 1f - (1f - t) * (1f - t)
                        val px = boardPadding + (p.startX + p.vx * eased * 0.28f) * innerSize
                        val py = boardPadding + (p.startY + p.vy * eased * 0.28f + t * t * 0.18f) * innerSize
                        val pSize = cellSize * p.sizeRatio * (1f - t * 0.72f)
                        withTransform({
                            rotate(degrees = p.rotationSpeed * t, pivot = Offset(px, py))
                        }) {
                            drawRoundRect(
                                color = p.color.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                                topLeft = Offset(px - pSize / 2f, py - pSize / 2f),
                                size = Size(pSize, pSize),
                                cornerRadius = CornerRadius(pSize * 0.34f, pSize * 0.34f)
                            )
                        }
                    }
                }
            }
        }

        callouts.forEach { callout ->
            key(callout.id) {
                CalloutBubble(
                    callout = callout,
                    onFinished = { callouts.remove(callout) }
                )
            }
        }
    }
}

@Composable
private fun CalloutBubble(
    callout: FloatingCallout,
    onFinished: () -> Unit
) {
    val progress = remember(callout.id) { Animatable(0f) }
    val scale = remember(callout.id) { Animatable(0.45f) }

    LaunchedEffect(callout.id) {
        launch {
            scale.animateTo(
                if (callout.isBig) 1.12f else 1.0f,
                spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)
            )
        }
        progress.animateTo(1f, tween(980, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val yOffset = (-64f * progress.value).dp
        val alpha = if (progress.value < 0.65f) 1f else ((1f - progress.value) / 0.35f).coerceIn(0f, 1f)

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = callout.containerColor.copy(alpha = 0.94f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .offset(y = yOffset)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    rotationZ = if (callout.isBig) -2.5f * (1f - progress.value) else 0f
                    this.alpha = alpha
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                if (callout.secondaryText != null) {
                    Text(
                        text = callout.secondaryText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = if (callout.isBig) 22.sp else 18.sp
                        ),
                        color = callout.accent
                    )
                }
                Text(
                    text = callout.primaryText,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = callout.accent
                )
            }
        }
    }
}

fun DrawScope.drawBlockWithRadii(
    path: Path,
    left: Float,
    top: Float,
    cellSize: Float,
    tl: Float,
    tr: Float,
    br: Float,
    bl: Float,
    swatch: BlockSwatch,
    scale: Float = 1f,
    alpha: Float = 1f,
    highlightBorder: Boolean = false,
    borderAlpha: Float = 1f
) {
    val sSize = cellSize * scale
    val inset = (cellSize - sSize) / 2f
    val x = left + inset
    val y = top + inset

    path.reset()
    path.addRoundRect(
        RoundRect(
            left = x,
            top = y,
            right = x + sSize,
            bottom = y + sSize,
            topLeftCornerRadius = CornerRadius(tl * scale, tl * scale),
            topRightCornerRadius = CornerRadius(tr * scale, tr * scale),
            bottomRightCornerRadius = CornerRadius(br * scale, br * scale),
            bottomLeftCornerRadius = CornerRadius(bl * scale, bl * scale)
        )
    )

    drawPath(
        path = path,
        color = swatch.fill.copy(alpha = alpha)
    )

    if (highlightBorder) {
        drawPath(
            path = path,
            color = swatch.glow.copy(alpha = 0.85f * alpha * borderAlpha),
            style = Stroke(width = (cellSize * 0.065f).coerceAtLeast(1.8f))
        )
    }
}

fun DrawScope.drawConnectedBlock(
    path: Path,
    left: Float,
    top: Float,
    cellSize: Float,
    outerRadius: Float,
    innerRadius: Float,
    swatch: BlockSwatch,
    connectTop: Boolean,
    connectBottom: Boolean,
    connectLeft: Boolean,
    connectRight: Boolean,
    scale: Float = 1f,
    alpha: Float = 1f,
    highlightBorder: Boolean = false,
    borderAlpha: Float = 1f
) {
    drawBlockWithRadii(
        path = path,
        left = left,
        top = top,
        cellSize = cellSize,
        tl = if (!connectTop && !connectLeft) outerRadius else innerRadius,
        tr = if (!connectTop && !connectRight) outerRadius else innerRadius,
        br = if (!connectBottom && !connectRight) outerRadius else innerRadius,
        bl = if (!connectBottom && !connectLeft) outerRadius else innerRadius,
        swatch = swatch,
        scale = scale,
        alpha = alpha,
        highlightBorder = highlightBorder,
        borderAlpha = borderAlpha
    )
}

fun DrawScope.drawPieceCells(
    path: Path,
    piece: PieceDef,
    swatch: BlockSwatch,
    startX: Float,
    startY: Float,
    cellSize: Float,
    gap: Float,
    alpha: Float = 1f
) {
    val cellSet = piece.cells.toHashSet()
    val outer = cellSize * 0.30f
    val inner = cellSize * 0.08f

    for (cell in piece.cells) {
        val connectTop = CellPos(cell.row - 1, cell.col) in cellSet
        val connectBottom = CellPos(cell.row + 1, cell.col) in cellSet
        val connectLeft = CellPos(cell.row, cell.col - 1) in cellSet
        val connectRight = CellPos(cell.row, cell.col + 1) in cellSet

        drawConnectedBlock(
            path = path,
            left = startX + cell.col * (cellSize + gap),
            top = startY + cell.row * (cellSize + gap),
            cellSize = cellSize,
            outerRadius = outer,
            innerRadius = inner,
            swatch = swatch,
            connectTop = connectTop,
            connectBottom = connectBottom,
            connectLeft = connectLeft,
            connectRight = connectRight,
            scale = 1f,
            alpha = alpha,
            highlightBorder = false
        )
    }
}
