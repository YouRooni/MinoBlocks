package dev.rooni.tessera.engine

data class ClearOutcome(
    val nextMask: Long,
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    val clearedMask: Long
) {
    val linesCount: Int get() = clearedRows.size + clearedCols.size
}

object Bitboard {
    const val SIZE = 8
    const val CELLS = 64

    val rowMasks: LongArray = LongArray(SIZE) { r ->
        0xFFL shl (r * SIZE)
    }

    val colMasks: LongArray = LongArray(SIZE) { c ->
        var m = 0L
        for (r in 0 until SIZE) {
            m = m or (1L shl (r * SIZE + c))
        }
        m
    }

    fun maskFromColors(colors: IntArray): Long {
        var mask = 0L
        for (i in 0 until CELLS) {
            if (colors[i] != 0) mask = mask or (1L shl i)
        }
        return mask
    }

    fun canPlace(mask: Long, piece: PieceDef, row: Int, col: Int): Boolean {
        if (row < 0 || col < 0 || row + piece.height > SIZE || col + piece.width > SIZE) {
            return false
        }
        val shifted = piece.shiftedMask(row, col)
        return (mask and shifted) == 0L
    }

    fun placeAndClearMask(mask: Long, shiftedPieceMask: Long): Long {
        val placed = mask or shiftedPieceMask
        var clearMask = 0L
        for (r in 0 until SIZE) {
            val rm = rowMasks[r]
            if ((placed and rm) == rm) {
                clearMask = clearMask or rm
            }
        }
        for (c in 0 until SIZE) {
            val cm = colMasks[c]
            if ((placed and cm) == cm) {
                clearMask = clearMask or cm
            }
        }
        return placed and clearMask.inv()
    }

    fun previewClears(mask: Long, piece: PieceDef, row: Int, col: Int): ClearOutcome {
        val placed = mask or piece.shiftedMask(row, col)
        val rows = ArrayList<Int>(4)
        val cols = ArrayList<Int>(4)
        var clearMask = 0L

        for (r in 0 until SIZE) {
            val rm = rowMasks[r]
            if ((placed and rm) == rm) {
                rows.add(r)
                clearMask = clearMask or rm
            }
        }
        for (c in 0 until SIZE) {
            val cm = colMasks[c]
            if ((placed and cm) == cm) {
                cols.add(c)
                clearMask = clearMask or cm
            }
        }

        return ClearOutcome(
            nextMask = placed and clearMask.inv(),
            clearedRows = rows,
            clearedCols = cols,
            clearedMask = clearMask
        )
    }

    fun canFitAnywhere(mask: Long, piece: PieceDef): Boolean {
        val maxRow = SIZE - piece.height
        val maxCol = SIZE - piece.width
        for (r in 0..maxRow) {
            for (c in 0..maxCol) {
                if ((mask and piece.shiftedMask(r, c)) == 0L) {
                    return true
                }
            }
        }
        return false
    }

    fun occupancyRatio(mask: Long): Float = mask.countOneBits().toFloat() / CELLS.toFloat()
}
