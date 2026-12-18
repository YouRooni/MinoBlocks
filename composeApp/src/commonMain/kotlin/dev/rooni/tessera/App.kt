package dev.rooni.tessera

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.rooni.tessera.engine.Bitboard
import dev.rooni.tessera.engine.GameEngine
import dev.rooni.tessera.engine.PieceCatalog
import dev.rooni.tessera.engine.PieceDef
import dev.rooni.tessera.i18n.AppLanguage
import dev.rooni.tessera.i18n.resolveStrings
import dev.rooni.tessera.platform.GameRepository
import dev.rooni.tessera.platform.PlatformPredictiveBackHandler
import dev.rooni.tessera.platform.createHapticEngine
import dev.rooni.tessera.platform.createKeyValueStore
import dev.rooni.tessera.platform.currentTimeMillis
import dev.rooni.tessera.platform.systemLanguageCode
import dev.rooni.tessera.ui.BoardCanvas
import dev.rooni.tessera.ui.DragOriginInfo
import dev.rooni.tessera.ui.FloatingPieceLayer
import dev.rooni.tessera.ui.GameOverOverlay
import dev.rooni.tessera.ui.GameTopBar
import dev.rooni.tessera.ui.HomeScreen
import dev.rooni.tessera.ui.HoverPreview
import dev.rooni.tessera.ui.PieceTray
import dev.rooni.tessera.ui.ScoreBlock
import dev.rooni.tessera.ui.SettingsScreen
import dev.rooni.tessera.ui.TesseraTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class MainRoute {
    HOME,
    GAME
}

private data class ActiveDrag(
    val slotIndex: Int,
    val piece: PieceDef,
    val colorIndex: Int,
    val startPointerInRoot: Offset,
    val origin: DragOriginInfo
)

private data class SettlingPiece(
    val slotIndex: Int,
    val piece: PieceDef,
    val colorIndex: Int,
    val fromCenter: Offset,
    val toCenter: Offset
)

private data class ReturningPiece(
    val slotIndex: Int,
    val piece: PieceDef,
    val colorIndex: Int,
    val fromCenter: Offset,
    val fromCellSize: Float,
    val fromGap: Float,
    val origin: DragOriginInfo
)

@Composable
fun App() {
    val repository = remember { GameRepository(createKeyValueStore()) }
    val haptics = remember { createHapticEngine() }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf(repository.loadSettings()) }
    var seedCounter by remember { mutableLongStateOf(1L) }

    val engine = remember {
        val initial = GameEngine(initialSeed = currentTimeMillis() xor 0x517CC1B727220A95L)
        repository.loadGame()?.let { saved ->
            initial.restore(saved)
        }
        initial
    }

    var snapshot by remember { mutableStateOf(engine.snapshot()) }
    var mainRoute by remember { mutableStateOf(MainRoute.HOME) }
    var settingsOpen by remember { mutableStateOf(false) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveFromRight by remember { mutableStateOf(false) }
    val settingsVisibility = remember { Animatable(0f) }

    var boardBounds by remember { mutableStateOf(Rect.Zero) }
    var activeDrag by remember { mutableStateOf<ActiveDrag?>(null) }
    val dragPointerState = remember { mutableStateOf(Offset.Zero) }
    var settlingPiece by remember { mutableStateOf<SettlingPiece?>(null) }
    var returningPiece by remember { mutableStateOf<ReturningPiece?>(null) }
    var dragAnimJob by remember { mutableStateOf<Job?>(null) }
    var hoverPreview by remember { mutableStateOf<HoverPreview?>(null) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var showGameOverDialog by remember { mutableStateOf(false) }
    var sweepVersion by remember { mutableLongStateOf(0L) }
    var sweepBoardColors by remember { mutableStateOf<IntArray?>(null) }

    val pickupProgress = remember { Animatable(0f) }
    val settleProgress = remember { Animatable(0f) }
    val returnProgress = remember { Animatable(0f) }

    val strings = remember(settings.languageCode) {
        resolveStrings(
            language = AppLanguage.fromCode(settings.languageCode),
            systemLanguageCode = systemLanguageCode()
        )
    }

    val fingerClearancePx = with(density) { 44.dp.toPx() }

    LaunchedEffect(snapshot.eventVersion) {
        repository.saveGame(engine.toSavedState())
    }

    LaunchedEffect(snapshot.isGameOver, mainRoute) {
        if (mainRoute == MainRoute.GAME && snapshot.isGameOver) {
            delay(560L)
            showGameOverDialog = true
        } else {
            showGameOverDialog = false
        }
    }

    fun cancelActiveDragAnimations() {
        dragAnimJob?.cancel()
        dragAnimJob = null
        activeDrag = null
        settlingPiece = null
        returningPiece = null
        hoverPreview = null
    }

    fun openSettings() {
        cancelActiveDragAnimations()
        haptics.onUiTap(settings.hapticLevel)
        predictiveBackProgress = 0f
        settingsOpen = true
        scope.launch {
            settingsVisibility.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
    }

    fun closeSettings(fromPredictive: Boolean) {
        if (!settingsOpen) return
        settingsOpen = false
        if (!fromPredictive) {
            haptics.onUiTap(settings.hapticLevel)
        }
        scope.launch {
            settingsVisibility.animateTo(0f, tween(if (fromPredictive) 160 else 210, easing = FastOutSlowInEasing))
            predictiveBackProgress = 0f
        }
    }

    PlatformPredictiveBackHandler(
        enabled = settingsOpen,
        onProgress = { progress, fromRight ->
            predictiveBackProgress = progress
            predictiveFromRight = fromRight
        },
        onCancel = {
            predictiveBackProgress = 0f
        },
        onBack = {
            closeSettings(fromPredictive = true)
        }
    )

    PlatformPredictiveBackHandler(
        enabled = !settingsOpen && showRestartConfirm,
        onProgress = { _, _ -> },
        onCancel = {},
        onBack = { showRestartConfirm = false }
    )

    fun freshSeed(): Long {
        seedCounter++
        return currentTimeMillis() xor (seedCounter * -7046029254386353131L)
    }

    fun restartWithSweep() {
        cancelActiveDragAnimations()
        val hadBlocks = snapshot.boardMask != 0L
        if (hadBlocks) {
            sweepBoardColors = snapshot.boardColors.copyOf()
            sweepVersion++
            haptics.onLineClear(settings.hapticLevel, lines = 2, combo = 1, isFullClear = false)
        } else {
            haptics.onUiTap(settings.hapticLevel)
        }
        showGameOverDialog = false
        snapshot = engine.newGame(freshSeed())
    }

    fun boardMetrics(): Pair<Float, Float> {
        val w = boardBounds.width
        if (w <= 0f) return 40f to 4f
        val pad = w * 0.028f
        val inner = w - pad * 2f
        val gap = inner * 0.015f
        val cell = (inner - gap * (Bitboard.SIZE - 1)) / Bitboard.SIZE
        return cell to gap
    }

    fun targetPieceCenterInRoot(piece: PieceDef, row: Int, col: Int): Offset {
        val (cellSize, gap) = boardMetrics()
        val pad = boardBounds.width * 0.028f
        val step = cellSize + gap
        val startX = boardBounds.left + pad + col * step
        val startY = boardBounds.top + pad + row * step
        val pieceW = piece.width * cellSize + (piece.width - 1) * gap
        val pieceH = piece.height * cellSize + (piece.height - 1) * gap
        return Offset(startX + pieceW / 2f, startY + pieceH / 2f)
    }

    fun liftedCenterForDrag(drag: ActiveDrag, pointerInRoot: Offset): Offset {
        if (!drag.origin.isTouch) return pointerInRoot
        val sens = settings.dragSensitivity
        val effectivePointer = Offset(
            x = drag.startPointerInRoot.x + (pointerInRoot.x - drag.startPointerInRoot.x) * sens,
            y = drag.startPointerInRoot.y + (pointerInRoot.y - drag.startPointerInRoot.y) * sens
        )
        val (cellSize, gap) = boardMetrics()
        val pieceHeightPx = drag.piece.height * cellSize + (drag.piece.height - 1) * gap
        val lift = pieceHeightPx / 2f + fingerClearancePx
        return Offset(effectivePointer.x, effectivePointer.y - lift)
    }

    fun computeSnap(piece: PieceDef, colorIndex: Int, dragCenterInRoot: Offset): HoverPreview? {
        if (boardBounds == Rect.Zero) return null
        val (cellSize, gap) = boardMetrics()
        val step = cellSize + gap
        val pad = boardBounds.width * 0.028f
        val originX = boardBounds.left + pad
        val originY = boardBounds.top + pad

        val pieceWidthPx = piece.width * cellSize + (piece.width - 1) * gap
        val pieceHeightPx = piece.height * cellSize + (piece.height - 1) * gap
        val topLeftX = dragCenterInRoot.x - pieceWidthPx / 2f
        val topLeftY = dragCenterInRoot.y - pieceHeightPx / 2f

        val rawCol = (topLeftX - originX) / step
        val rawRow = (topLeftY - originY) / step

        val baseRow = rawRow.roundToInt()
        val baseCol = rawCol.roundToInt()

        var bestRow = -1
        var bestCol = -1
        var bestDist = 0.68f

        for (dr in -1..1) {
            for (dc in -1..1) {
                val r = baseRow + dr
                val c = baseCol + dc
                if (!Bitboard.canPlace(snapshot.boardMask, piece, r, c)) continue
                val dist = hypot(r - rawRow, c - rawCol)
                if (dist < bestDist) {
                    bestDist = dist
                    bestRow = r
                    bestCol = c
                }
            }
        }

        if (bestRow < 0) return null
        val outcome = Bitboard.previewClears(snapshot.boardMask, piece, bestRow, bestCol)
        return HoverPreview(
            piece = piece,
            colorIndex = colorIndex,
            row = bestRow,
            col = bestCol,
            clearedRows = outcome.clearedRows.toSet(),
            clearedCols = outcome.clearedCols.toSet()
        )
    }

    fun updateDrag(pointerInRoot: Offset) {
        val current = activeDrag ?: return
        dragPointerState.value = pointerInRoot
        val liftedCenter = liftedCenterForDrag(current, pointerInRoot)
        val nextPreview = computeSnap(current.piece, current.colorIndex, liftedCenter)
        val prevPreview = hoverPreview
        if (nextPreview != prevPreview) {
            hoverPreview = nextPreview
        }

        if (nextPreview != null) {
            val changedCell = prevPreview == null ||
                prevPreview.row != nextPreview.row ||
                prevPreview.col != nextPreview.col
            if (changedCell) {
                val hasClear = nextPreview.clearedRows.isNotEmpty() || nextPreview.clearedCols.isNotEmpty()
                val prevHadClear = prevPreview != null &&
                    (prevPreview.clearedRows.isNotEmpty() || prevPreview.clearedCols.isNotEmpty())
                if (hasClear && !prevHadClear) {
                    haptics.onLinePreviewReady(settings.hapticLevel)
                } else {
                    haptics.onCellHover(settings.hapticLevel)
                }
            }
        }
    }

    fun finishDrag() {
        val current = activeDrag
        val preview = hoverPreview
        val currentPickup = pickupProgress.value.coerceIn(0f, 1f)
        activeDrag = null
        if (current == null) {
            hoverPreview = null
            return
        }

        val (boardCell, boardGap) = boardMetrics()
        val liftedTarget = liftedCenterForDrag(current, dragPointerState.value)
        val visualCenter = Offset(
            x = current.origin.slotCenterInRoot.x + (liftedTarget.x - current.origin.slotCenterInRoot.x) * currentPickup,
            y = current.origin.slotCenterInRoot.y + (liftedTarget.y - current.origin.slotCenterInRoot.y) * currentPickup
        )
        val visualCell = current.origin.trayCellSizePx + (boardCell - current.origin.trayCellSizePx) * currentPickup
        val visualGap = current.origin.trayGapPx + (boardGap - current.origin.trayGapPx) * currentPickup

        if (preview != null) {
            val toCenter = targetPieceCenterInRoot(current.piece, preview.row, preview.col)
            val snapDist = hypot(toCenter.x - visualCenter.x, toCenter.y - visualCenter.y)

            val commitPlacement: () -> Unit = {
                hoverPreview = null
                val next = engine.place(current.slotIndex, preview.row, preview.col)
                if (next != null) {
                    snapshot = next
                    val ev = next.lastEvent
                    if (ev != null) {
                        val lines = ev.clearedRows.size + ev.clearedCols.size
                        when {
                            ev.isGameOver -> haptics.onGameOver(settings.hapticLevel)
                            lines > 0 -> haptics.onLineClear(settings.hapticLevel, lines, ev.comboAfter, ev.isFullClear)
                            else -> haptics.onPlace(settings.hapticLevel)
                        }
                    }
                }
            }

            if (snapDist > 3f) {
                settlingPiece = SettlingPiece(
                    slotIndex = current.slotIndex,
                    piece = current.piece,
                    colorIndex = current.colorIndex,
                    fromCenter = visualCenter,
                    toCenter = toCenter
                )
                dragAnimJob?.cancel()
                dragAnimJob = scope.launch {
                    settleProgress.snapTo(0f)
                    settleProgress.animateTo(1f, tween(85, easing = FastOutSlowInEasing))
                    commitPlacement()
                    settlingPiece = null
                    dragAnimJob = null
                }
            } else {
                commitPlacement()
            }
            return
        }

        hoverPreview = null
        haptics.onReturnToTray(settings.hapticLevel)
        returningPiece = ReturningPiece(
            slotIndex = current.slotIndex,
            piece = current.piece,
            colorIndex = current.colorIndex,
            fromCenter = visualCenter,
            fromCellSize = visualCell,
            fromGap = visualGap,
            origin = current.origin
        )
        dragAnimJob?.cancel()
        dragAnimJob = scope.launch {
            returnProgress.snapTo(0f)
            returnProgress.animateTo(1f, tween(145, easing = FastOutSlowInEasing))
            returningPiece = null
            dragAnimJob = null
        }
    }

    fun tryStartDrag(slotIndex: Int, rootPointer: Offset, origin: DragOriginInfo): Boolean {
        if (activeDrag != null || settlingPiece != null || returningPiece != null) return false
        val slot = snapshot.tray.getOrNull(slotIndex) ?: return false
        if (slot.placed) return false
        val piece = PieceCatalog.byId[slot.pieceId] ?: return false
        haptics.onPickUp(settings.hapticLevel)
        dragPointerState.value = rootPointer
        activeDrag = ActiveDrag(slotIndex, piece, slot.colorIndex, rootPointer, origin)
        scope.launch {
            pickupProgress.snapTo(0f)
            pickupProgress.animateTo(
                1f,
                spring(dampingRatio = 0.72f, stiffness = 680f)
            )
        }
        updateDrag(rootPointer)
        return true
    }

    fun updateDragForSlot(slotIndex: Int, pointerInRoot: Offset) {
        if (activeDrag?.slotIndex != slotIndex) return
        updateDrag(pointerInRoot)
    }

    fun finishDragForSlot(slotIndex: Int) {
        if (activeDrag?.slotIndex != slotIndex) return
        finishDrag()
    }

    fun cancelDragForSlot(slotIndex: Int) {
        if (activeDrag?.slotIndex != slotIndex) return
        activeDrag = null
        hoverPreview = null
    }

    val hiddenTraySlot = activeDrag?.slotIndex ?: settlingPiece?.slotIndex ?: returningPiece?.slotIndex

    TesseraTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val baseScale = 1f - (settingsVisibility.value * (1f - predictiveBackProgress)) * 0.04f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = baseScale
                        scaleY = baseScale
                    }
            ) {
                AnimatedContent(
                    targetState = mainRoute,
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    }
                ) { currentRoute ->
                    when (currentRoute) {
                        MainRoute.HOME -> {
                            val hasActiveGame = (snapshot.score > 0 || snapshot.boardMask != 0L) && !snapshot.isGameOver
                            HomeScreen(
                                bestScore = snapshot.bestScore,
                                hasActiveGame = hasActiveGame,
                                strings = strings,
                                onPlayOrContinue = {
                                    haptics.onUiTap(settings.hapticLevel)
                                    if (snapshot.isGameOver) {
                                        snapshot = engine.newGame(freshSeed())
                                    }
                                    mainRoute = MainRoute.GAME
                                },
                                onNewGame = {
                                    haptics.onUiTap(settings.hapticLevel)
                                    snapshot = engine.newGame(freshSeed())
                                    mainRoute = MainRoute.GAME
                                },
                                onOpenSettings = { openSettings() }
                            )
                        }

                        MainRoute.GAME -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val isLandscape = maxWidth > maxHeight * 1.12f

                                    if (isLandscape) {
                                        val boardSide = minOf(
                                            maxHeight - 48.dp,
                                            maxWidth * 0.50f,
                                            520.dp
                                        ).coerceAtLeast(240.dp)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .widthIn(max = 940.dp)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                GameTopBar(
                                                    bestScore = snapshot.bestScore,
                                                    strings = strings,
                                                    onHomeClick = {
                                                        cancelActiveDragAnimations()
                                                        haptics.onUiTap(settings.hapticLevel)
                                                        mainRoute = MainRoute.HOME
                                                    },
                                                    onRestartClick = {
                                                        haptics.onUiTap(settings.hapticLevel)
                                                        if (snapshot.score > 0 && !snapshot.isGameOver) {
                                                            showRestartConfirm = true
                                                        } else {
                                                            restartWithSweep()
                                                        }
                                                    },
                                                    onSettingsClick = { openSettings() },
                                                    modifier = Modifier.width(boardSide)
                                                )

                                                Spacer(Modifier.height(10.dp))

                                                BoardCanvas(
                                                    snapshot = snapshot,
                                                    hoverPreview = hoverPreview,
                                                    sweepVersion = sweepVersion,
                                                    sweepBoardColors = sweepBoardColors,
                                                    strings = strings,
                                                    onBoardBoundsChanged = { boardBounds = it },
                                                    modifier = Modifier.size(boardSide)
                                                )
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .width(210.dp)
                                                    .height(boardSide + 58.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                ScoreBlock(
                                                    score = snapshot.score,
                                                    combo = snapshot.combo,
                                                    movesSinceClear = snapshot.movesSinceClear,
                                                    strings = strings
                                                )

                                                Box(modifier = Modifier.weight(1f)) {
                                                    PieceTray(
                                                        boardMask = snapshot.boardMask,
                                                        tray = snapshot.tray,
                                                        draggingSlotIndex = hiddenTraySlot,
                                                        trayHeight = 120.dp,
                                                        vertical = true,
                                                        onDragStart = { slotIndex, rootPointer, origin ->
                                                            tryStartDrag(slotIndex, rootPointer, origin)
                                                        },
                                                        onDragMove = { slotIndex, rootPointer ->
                                                            updateDragForSlot(slotIndex, rootPointer)
                                                        },
                                                        onDragEnd = { slotIndex ->
                                                            finishDragForSlot(slotIndex)
                                                        },
                                                        onDragCancel = { slotIndex ->
                                                            cancelDragForSlot(slotIndex)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        val topBarHeight = 48.dp
                                        val scoreMinHeight = 96.dp
                                        val trayHeight = (maxHeight * 0.145f).coerceIn(92.dp, 118.dp)
                                        val boardSide = minOf(
                                            maxWidth,
                                            maxHeight - topBarHeight - scoreMinHeight - trayHeight - 28.dp,
                                            500.dp
                                        ).coerceAtLeast(220.dp)

                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .widthIn(max = 520.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            GameTopBar(
                                                bestScore = snapshot.bestScore,
                                                strings = strings,
                                                onHomeClick = {
                                                    cancelActiveDragAnimations()
                                                    haptics.onUiTap(settings.hapticLevel)
                                                    mainRoute = MainRoute.HOME
                                                },
                                                onRestartClick = {
                                                    haptics.onUiTap(settings.hapticLevel)
                                                    if (snapshot.score > 0 && !snapshot.isGameOver) {
                                                        showRestartConfirm = true
                                                    } else {
                                                        restartWithSweep()
                                                    }
                                                },
                                                onSettingsClick = { openSettings() }
                                            )

                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                ScoreBlock(
                                                    score = snapshot.score,
                                                    combo = snapshot.combo,
                                                    movesSinceClear = snapshot.movesSinceClear,
                                                    strings = strings
                                                )
                                            }

                                            BoardCanvas(
                                                snapshot = snapshot,
                                                hoverPreview = hoverPreview,
                                                sweepVersion = sweepVersion,
                                                sweepBoardColors = sweepBoardColors,
                                                strings = strings,
                                                onBoardBoundsChanged = { boardBounds = it },
                                                modifier = Modifier.size(boardSide)
                                            )

                                            Spacer(Modifier.height(14.dp))

                                            PieceTray(
                                                boardMask = snapshot.boardMask,
                                                tray = snapshot.tray,
                                                draggingSlotIndex = hiddenTraySlot,
                                                trayHeight = trayHeight,
                                                vertical = false,
                                                onDragStart = { slotIndex, rootPointer, origin ->
                                                    tryStartDrag(slotIndex, rootPointer, origin)
                                                },
                                                onDragMove = { slotIndex, rootPointer ->
                                                    updateDragForSlot(slotIndex, rootPointer)
                                                },
                                                onDragEnd = { slotIndex ->
                                                    finishDragForSlot(slotIndex)
                                                },
                                                onDragCancel = { slotIndex ->
                                                    cancelDragForSlot(slotIndex)
                                                }
                                            )
                                        }
                                    }
                                }

                                val drag = activeDrag
                                if (drag != null) {
                                    val (boardCell, boardGap) = boardMetrics()
                                    FloatingPieceLayer(
                                        piece = drag.piece,
                                        colorIndex = drag.colorIndex,
                                        centerProvider = {
                                            val t = pickupProgress.value.coerceIn(0f, 1.15f)
                                            val targetCenter = liftedCenterForDrag(drag, dragPointerState.value)
                                            Offset(
                                                x = drag.origin.slotCenterInRoot.x + (targetCenter.x - drag.origin.slotCenterInRoot.x) * t,
                                                y = drag.origin.slotCenterInRoot.y + (targetCenter.y - drag.origin.slotCenterInRoot.y) * t
                                            )
                                        },
                                        cellSizeProvider = {
                                            val t = pickupProgress.value.coerceIn(0f, 1.15f)
                                            drag.origin.trayCellSizePx + (boardCell - drag.origin.trayCellSizePx) * t
                                        },
                                        gapProvider = {
                                            val t = pickupProgress.value.coerceIn(0f, 1.15f)
                                            drag.origin.trayGapPx + (boardGap - drag.origin.trayGapPx) * t
                                        },
                                        alpha = 0.96f
                                    )
                                }

                                val settling = settlingPiece
                                if (settling != null) {
                                    val (boardCell, boardGap) = boardMetrics()
                                    FloatingPieceLayer(
                                        piece = settling.piece,
                                        colorIndex = settling.colorIndex,
                                        centerProvider = {
                                            val t = settleProgress.value
                                            Offset(
                                                x = settling.fromCenter.x + (settling.toCenter.x - settling.fromCenter.x) * t,
                                                y = settling.fromCenter.y + (settling.toCenter.y - settling.fromCenter.y) * t
                                            )
                                        },
                                        cellSizeProvider = { boardCell },
                                        gapProvider = { boardGap },
                                        alpha = 1f
                                    )
                                }

                                val returning = returningPiece
                                if (returning != null) {
                                    FloatingPieceLayer(
                                        piece = returning.piece,
                                        colorIndex = returning.colorIndex,
                                        centerProvider = {
                                            val t = returnProgress.value
                                            Offset(
                                                x = returning.fromCenter.x + (returning.origin.slotCenterInRoot.x - returning.fromCenter.x) * t,
                                                y = returning.fromCenter.y + (returning.origin.slotCenterInRoot.y - returning.fromCenter.y) * t
                                            )
                                        },
                                        cellSizeProvider = {
                                            val t = returnProgress.value
                                            returning.fromCellSize + (returning.origin.trayCellSizePx - returning.fromCellSize) * t
                                        },
                                        gapProvider = {
                                            val t = returnProgress.value
                                            returning.fromGap + (returning.origin.trayGapPx - returning.fromGap) * t
                                        },
                                        alpha = 1f
                                    )
                                }

                                GameOverOverlay(
                                    visible = showGameOverDialog,
                                    score = snapshot.score,
                                    bestScore = snapshot.bestScore,
                                    totalLines = snapshot.totalLines,
                                    isNewBest = snapshot.lastEvent?.isNewBest == true,
                                    strings = strings,
                                    onPlayAgain = {
                                        if (showGameOverDialog) restartWithSweep()
                                    }
                                )

                                if (showRestartConfirm) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.52f))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = { showRestartConfirm = false }
                                            )
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(30.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            tonalElevation = 8.dp,
                                            modifier = Modifier
                                                .widthIn(min = 280.dp, max = 340.dp)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = {}
                                                )
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(24.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(
                                                    text = strings.confirmRestartTitle,
                                                    style = MaterialTheme.typography.headlineMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = strings.confirmRestartBody,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    dev.rooni.tessera.ui.ExpressiveTonalButton(
                                                        onClick = { showRestartConfirm = false },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(46.dp)
                                                    ) {
                                                        Text(strings.cancel, maxLines = 1)
                                                    }
                                                    dev.rooni.tessera.ui.ExpressiveButton(
                                                        onClick = {
                                                            showRestartConfirm = false
                                                            restartWithSweep()
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(46.dp)
                                                    ) {
                                                        Text(strings.confirm, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (settingsOpen || settingsVisibility.value > 0.001f) {
                val scrimAlpha = (settingsVisibility.value * (1f - predictiveBackProgress * 0.75f) * 0.36f)
                    .coerceIn(0f, 0.36f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )

                val p = predictiveBackProgress
                val vis = settingsVisibility.value
                val cornerDp = (p * 32f).dp
                val scale = (1f - p * 0.11f) * (0.94f + 0.06f * vis)
                val slideSign = if (predictiveFromRight) -1f else 1f

                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = slideSign * p * 36.dp.toPx() + (1f - vis) * size.width * 0.22f
                            alpha = vis
                        }
                        .clip(RoundedCornerShape(cornerDp)),
                    shadowElevation = if (p > 0.01f) 16.dp else 0.dp,
                    color = MaterialTheme.colorScheme.background
                ) {
                    SettingsScreen(
                        settings = settings,
                        strings = strings,
                        onUpdate = { nextSettings ->
                            settings = nextSettings
                            repository.saveSettings(nextSettings)
                        },
                        onHapticPreview = { level ->
                            haptics.onLineClear(level, lines = 2, combo = 2, isFullClear = false)
                        },
                        onStepTick = {
                            haptics.onUiTap(settings.hapticLevel)
                        },
                        onBack = { closeSettings(fromPredictive = false) }
                    )
                }
            }
        }
    }
}
