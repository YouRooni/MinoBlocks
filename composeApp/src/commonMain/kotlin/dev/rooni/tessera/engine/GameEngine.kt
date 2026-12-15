package dev.rooni.tessera.engine

enum class HapticLevel {
    OFF,
    NORMAL,
    RICH
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class GameSettings(
    val hapticLevel: HapticLevel = HapticLevel.NORMAL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val languageCode: String = "system",
    val dynamicColor: Boolean = true,
    val dragSensitivity: Float = 1.0f
)

data class TraySlot(
    val pieceId: Int,
    val colorIndex: Int,
    val placed: Boolean = false
)

data class SavedGameState(
    val boardColors: List<Int>,
    val tray: List<TraySlot>,
    val score: Int,
    val bestScore: Int,
    val combo: Int,
    val movesSinceClear: Int,
    val totalLines: Int,
    val prngState: Long,
    val bagIds: List<Int>,
    val isGameOver: Boolean
)

data class PlacementEvent(
    val placedCells: List<CellPos>,
    val placedColorIndex: Int,
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    val clearedCells: List<CellPos>,
    val clearedColors: Map<CellPos, Int>,
    val pointsGained: Int,
    val comboAfter: Int,
    val isFullClear: Boolean,
    val monoClearCount: Int,
    val isNewBest: Boolean,
    val isGameOver: Boolean,
    val centerRow: Float,
    val centerCol: Float
)

data class GameSnapshot(
    val boardColors: IntArray,
    val boardMask: Long,
    val tray: List<TraySlot>,
    val score: Int,
    val bestScore: Int,
    val combo: Int,
    val movesSinceClear: Int,
    val totalLines: Int,
    val isGameOver: Boolean,
    val lastEvent: PlacementEvent? = null,
    val eventVersion: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GameSnapshot) return false
        return boardMask == other.boardMask &&
            boardColors.contentEquals(other.boardColors) &&
            tray == other.tray &&
            score == other.score &&
            bestScore == other.bestScore &&
            combo == other.combo &&
            movesSinceClear == other.movesSinceClear &&
            totalLines == other.totalLines &&
            isGameOver == other.isGameOver &&
            eventVersion == other.eventVersion
    }

    override fun hashCode(): Int {
        var result = boardColors.contentHashCode()
        result = 31 * result + boardMask.hashCode()
        result = 31 * result + tray.hashCode()
        result = 31 * result + score
        result = 31 * result + bestScore
        result = 31 * result + combo
        result = 31 * result + movesSinceClear
        result = 31 * result + totalLines
        result = 31 * result + isGameOver.hashCode()
        result = 31 * result + eventVersion.hashCode()
        return result
    }
}

class GameEngine(
    initialSeed: Long,
    bestScore: Int = 0
) {
    private val colors = IntArray(Bitboard.CELLS)
    private var boardMask = 0L
    private var rng = SplitMix64(initialSeed)
    private var bag = mutableListOf<Int>()
    private var tray = mutableListOf<TraySlot>()
    private var score = 0
    private var best = bestScore
    private var combo = 0
    private var movesSinceClear = 0
    private var totalLines = 0
    private var gameOver = false
    private var eventVersion = 0L
    private var lastEvent: PlacementEvent? = null

    init {
        refillTray()
    }

    fun newGame(seed: Long): GameSnapshot {
        colors.fill(0)
        boardMask = 0L
        rng = SplitMix64(seed)
        bag.clear()
        score = 0
        combo = 0
        movesSinceClear = 0
        totalLines = 0
        gameOver = false
        lastEvent = null
        eventVersion++
        refillTray()
        return snapshot()
    }

    fun restore(saved: SavedGameState): GameSnapshot {
        colors.fill(0)
        saved.boardColors.take(Bitboard.CELLS).forEachIndexed { idx, c ->
            colors[idx] = c.coerceIn(0, 6)
        }
        boardMask = Bitboard.maskFromColors(colors)
        rng = SplitMix64(saved.prngState)
        bag = saved.bagIds.filter { it in PieceCatalog.byId }.toMutableList()
        tray = saved.tray
            .filter { it.pieceId in PieceCatalog.byId }
            .map { it.copy(colorIndex = it.colorIndex.coerceIn(1, 6)) }
            .toMutableList()
        score = saved.score.coerceAtLeast(0)
        best = maxOf(best, saved.bestScore.coerceAtLeast(0))
        combo = saved.combo.coerceAtLeast(0)
        movesSinceClear = saved.movesSinceClear.coerceIn(0, 3)
        totalLines = saved.totalLines.coerceAtLeast(0)
        lastEvent = null
        eventVersion++
        if (tray.size != 3 || tray.all { it.placed }) {
            refillTray()
        }
        gameOver = !hasAnyValidMove()
        return snapshot()
    }

    fun toSavedState(): SavedGameState = SavedGameState(
        boardColors = colors.toList(),
        tray = tray.toList(),
        score = score,
        bestScore = best,
        combo = combo,
        movesSinceClear = movesSinceClear,
        totalLines = totalLines,
        prngState = rng.state,
        bagIds = bag.toList(),
        isGameOver = gameOver
    )

    fun canPlace(slotIndex: Int, row: Int, col: Int): Boolean {
        if (gameOver) return false
        val slot = tray.getOrNull(slotIndex) ?: return false
        if (slot.placed) return false
        val piece = PieceCatalog.byId[slot.pieceId] ?: return false
        return Bitboard.canPlace(boardMask, piece, row, col)
    }

    fun place(slotIndex: Int, row: Int, col: Int): GameSnapshot? {
        if (!canPlace(slotIndex, row, col)) return null
        val slot = tray[slotIndex]
        val piece = PieceCatalog.byId.getValue(slot.pieceId)

        val placedCells = ArrayList<CellPos>(piece.cellCount)
        var colorLinks = 0
        for (cell in piece.cells) {
            val r = row + cell.row
            val c = col + cell.col
            if (r > 0 && colors[(r - 1) * Bitboard.SIZE + c] == slot.colorIndex) colorLinks++
            if (r < Bitboard.SIZE - 1 && colors[(r + 1) * Bitboard.SIZE + c] == slot.colorIndex) colorLinks++
            if (c > 0 && colors[r * Bitboard.SIZE + (c - 1)] == slot.colorIndex) colorLinks++
            if (c < Bitboard.SIZE - 1 && colors[r * Bitboard.SIZE + (c + 1)] == slot.colorIndex) colorLinks++
            placedCells.add(CellPos(r, c))
        }
        for (pos in placedCells) {
            colors[pos.row * Bitboard.SIZE + pos.col] = slot.colorIndex
        }

        val outcome = Bitboard.previewClears(boardMask, piece, row, col)
        val clearedCells = ArrayList<CellPos>()
        val clearedColors = HashMap<CellPos, Int>()

        var monoClears = 0
        for (r in outcome.clearedRows) {
            val firstColor = colors[r * Bitboard.SIZE]
            if (firstColor != 0 && (1 until Bitboard.SIZE).all { c -> colors[r * Bitboard.SIZE + c] == firstColor }) {
                monoClears++
            }
        }
        for (c in outcome.clearedCols) {
            val firstColor = colors[c]
            if (firstColor != 0 && (1 until Bitboard.SIZE).all { r -> colors[r * Bitboard.SIZE + c] == firstColor }) {
                monoClears++
            }
        }

        if (outcome.clearedMask != 0L) {
            for (i in 0 until Bitboard.CELLS) {
                if ((outcome.clearedMask and (1L shl i)) != 0L) {
                    val pos = CellPos(i / Bitboard.SIZE, i % Bitboard.SIZE)
                    clearedCells.add(pos)
                    clearedColors[pos] = colors[i]
                    colors[i] = 0
                }
            }
        }

        boardMask = outcome.nextMask
        tray[slotIndex] = slot.copy(placed = true)

        var gained = piece.cellCount + colorLinks * 2
        val lines = outcome.linesCount
        val isFullClear = lines > 0 && boardMask == 0L

        if (lines > 0) {
            combo += 1
            movesSinceClear = 0
            totalLines += lines
            val lineBase = 10 * lines * lines
            val multiplier = 1 + combo
            gained += lineBase * multiplier
            if (monoClears > 0) {
                gained += 150 * monoClears * maxOf(1, combo)
            }
            if (isFullClear) {
                gained += 300 * maxOf(1, combo)
            }
        } else {
            movesSinceClear += 1
            if (movesSinceClear >= 3) {
                combo = 0
            }
        }

        val previousBest = best
        score += gained
        val isNewBest = score > previousBest && previousBest > 0
        if (score > best) {
            best = score
        }

        if (tray.all { it.placed }) {
            refillTray()
        }

        gameOver = !hasAnyValidMove()
        eventVersion++

        val centerRow = row + (piece.height - 1) / 2f
        val centerCol = col + (piece.width - 1) / 2f

        lastEvent = PlacementEvent(
            placedCells = placedCells,
            placedColorIndex = slot.colorIndex,
            clearedRows = outcome.clearedRows,
            clearedCols = outcome.clearedCols,
            clearedCells = clearedCells,
            clearedColors = clearedColors,
            pointsGained = gained,
            comboAfter = combo,
            isFullClear = isFullClear,
            monoClearCount = monoClears,
            isNewBest = isNewBest,
            isGameOver = gameOver,
            centerRow = centerRow,
            centerCol = centerCol
        )

        return snapshot()
    }

    fun snapshot(): GameSnapshot = GameSnapshot(
        boardColors = colors.copyOf(),
        boardMask = boardMask,
        tray = tray.toList(),
        score = score,
        bestScore = best,
        combo = combo,
        movesSinceClear = movesSinceClear,
        totalLines = totalLines,
        isGameOver = gameOver,
        lastEvent = lastEvent,
        eventVersion = eventVersion
    )

    private fun refillTray() {
        val pieces = FairDealer.dealTrio(boardMask, score, bag, rng)
        val colorPool = mutableListOf(1, 2, 3, 4, 5, 6)
        rng.shuffle(colorPool)
        tray = pieces.mapIndexed { idx, def ->
            TraySlot(
                pieceId = def.id,
                colorIndex = colorPool[idx],
                placed = false
            )
        }.toMutableList()
    }

    private fun hasAnyValidMove(): Boolean {
        for (slot in tray) {
            if (slot.placed) continue
            val piece = PieceCatalog.byId[slot.pieceId] ?: continue
            if (Bitboard.canFitAnywhere(boardMask, piece)) {
                return true
            }
        }
        return false
    }
}
