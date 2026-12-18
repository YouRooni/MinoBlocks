package dev.rooni.tessera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.rooni.tessera.engine.Bitboard
import dev.rooni.tessera.engine.PieceCatalog
import dev.rooni.tessera.engine.PieceDef
import dev.rooni.tessera.engine.TraySlot

data class DragOriginInfo(
    val slotCenterInRoot: Offset,
    val trayCellSizePx: Float,
    val trayGapPx: Float,
    val isTouch: Boolean = true
)

@Composable
fun PieceTray(
    boardMask: Long,
    tray: List<TraySlot>,
    draggingSlotIndex: Int?,
    trayHeight: Dp,
    vertical: Boolean = false,
    onDragStart: (slotIndex: Int, rootPointer: Offset, origin: DragOriginInfo) -> Boolean,
    onDragMove: (slotIndex: Int, rootPointer: Offset) -> Unit,
    onDragEnd: (slotIndex: Int) -> Unit,
    onDragCancel: (slotIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (vertical) {
        Column(
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tray.forEachIndexed { index, slot ->
                val piece = PieceCatalog.byId[slot.pieceId]
                val canFit = !slot.placed && piece != null && Bitboard.canFitAnywhere(boardMask, piece)
                val isDragging = draggingSlotIndex == index

                TraySlotItem(
                    slot = slot,
                    piece = piece,
                    canFit = canFit,
                    isDragging = isDragging,
                    maxCellDp = 34.dp,
                    onDragStart = { rootPos, origin -> onDragStart(index, rootPos, origin) },
                    onDragMove = { rootPos -> onDragMove(index, rootPos) },
                    onDragEnd = { onDragEnd(index) },
                    onDragCancel = { onDragCancel(index) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(trayHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tray.forEachIndexed { index, slot ->
                val piece = PieceCatalog.byId[slot.pieceId]
                val canFit = !slot.placed && piece != null && Bitboard.canFitAnywhere(boardMask, piece)
                val isDragging = draggingSlotIndex == index

                TraySlotItem(
                    slot = slot,
                    piece = piece,
                    canFit = canFit,
                    isDragging = isDragging,
                    maxCellDp = 26.dp,
                    onDragStart = { rootPos, origin -> onDragStart(index, rootPos, origin) },
                    onDragMove = { rootPos -> onDragMove(index, rootPos) },
                    onDragEnd = { onDragEnd(index) },
                    onDragCancel = { onDragCancel(index) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

private class SlotDrawMetrics(
    var cellSizePx: Float = 20f,
    var gapPx: Float = 2f
)

@Composable
private fun TraySlotItem(
    slot: TraySlot,
    piece: PieceDef?,
    canFit: Boolean,
    isDragging: Boolean,
    maxCellDp: Dp,
    onDragStart: (Offset, DragOriginInfo) -> Boolean,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gameColors = LocalGameColors.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var slotWidthPx by remember { mutableFloatStateOf(0f) }
    var slotHeightPx by remember { mutableFloatStateOf(0f) }
    val drawMetrics = remember { SlotDrawMetrics() }
    val piecePath = remember { Path() }

    val appearScale = remember(slot.pieceId, slot.colorIndex) { Animatable(0.6f) }
    LaunchedEffect(slot.pieceId, slot.colorIndex, slot.placed) {
        if (!slot.placed) {
            appearScale.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val fitAlpha by animateFloatAsState(
        targetValue = if (!canFit) 0.34f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium)
    )
    val fitScale by animateFloatAsState(
        targetValue = if (canFit) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
    )

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                rootOrigin = coords.positionInRoot()
                slotWidthPx = coords.size.width.toFloat()
                slotHeightPx = coords.size.height.toFloat()
            }
            .pointerInput(slot.pieceId, slot.placed) {
                if (slot.placed || piece == null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val origin = DragOriginInfo(
                        slotCenterInRoot = Offset(
                            rootOrigin.x + slotWidthPx / 2f,
                            rootOrigin.y + slotHeightPx / 2f
                        ),
                        trayCellSizePx = drawMetrics.cellSizePx,
                        trayGapPx = drawMetrics.gapPx,
                        isTouch = down.type != PointerType.Mouse
                    )
                    val accepted = onDragStart(rootOrigin + down.position, origin)
                    if (!accepted) return@awaitEachGesture
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            onDragCancel()
                            break
                        }
                        if (!change.pressed) {
                            change.consume()
                            onDragEnd()
                            break
                        }
                        change.consume()
                        onDragMove(rootOrigin + change.position)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (piece != null && !slot.placed && !isDragging) {
            val swatch = gameColors.blocks[(slot.colorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = appearScale.value * fitScale
                        scaleX = s
                        scaleY = s
                        alpha = fitAlpha
                    }
            ) {
                val maxDim = maxOf(piece.width, piece.height, 3)
                val usable = minOf(size.width, size.height) * 0.84f
                val gap = usable * 0.042f
                val cellSize = ((usable - gap * (maxDim - 1)) / maxDim).coerceAtMost(maxCellDp.toPx())
                drawMetrics.cellSizePx = cellSize
                drawMetrics.gapPx = gap

                val totalW = piece.width * cellSize + (piece.width - 1) * gap
                val totalH = piece.height * cellSize + (piece.height - 1) * gap
                val startX = (size.width - totalW) / 2f
                val startY = (size.height - totalH) / 2f

                drawPieceCells(
                    path = piecePath,
                    piece = piece,
                    swatch = swatch,
                    startX = startX,
                    startY = startY,
                    cellSize = cellSize,
                    gap = gap
                )
            }
        }
    }
}

@Composable
fun FloatingPieceLayer(
    piece: PieceDef,
    colorIndex: Int,
    centerProvider: () -> Offset,
    cellSizeProvider: () -> Float,
    gapProvider: () -> Float,
    alpha: Float = 0.96f
) {
    val gameColors = LocalGameColors.current
    val swatch = gameColors.blocks[(colorIndex - 1).coerceIn(0, gameColors.blocks.lastIndex)]
    val piecePath = remember { Path() }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val centerInRoot = centerProvider()
        val cellSizePx = cellSizeProvider()
        val gapPx = gapProvider()
        val totalW = piece.width * cellSizePx + (piece.width - 1) * gapPx
        val totalH = piece.height * cellSizePx + (piece.height - 1) * gapPx
        val startX = centerInRoot.x - totalW / 2f
        val startY = centerInRoot.y - totalH / 2f

        drawPieceCells(
            path = piecePath,
            piece = piece,
            swatch = swatch,
            startX = startX,
            startY = startY,
            cellSize = cellSizePx,
            gap = gapPx,
            alpha = alpha
        )
    }
}
