package dev.rooni.tessera.engine

enum class PieceTier {
    MICRO,
    SMALL,
    MEDIUM,
    LARGE,
    GIANT
}

data class CellPos(val row: Int, val col: Int)

data class PieceDef(
    val id: Int,
    val tier: PieceTier,
    val cells: List<CellPos>
) {
    val width: Int = cells.maxOf { it.col } + 1
    val height: Int = cells.maxOf { it.row } + 1
    val cellCount: Int = cells.size
    val baseMask: Long = cells.fold(0L) { acc, c -> acc or (1L shl (c.row * 8 + c.col)) }

    fun shiftedMask(row: Int, col: Int): Long = baseMask shl (row * 8 + col)
}

object PieceCatalog {
    private fun def(id: Int, tier: PieceTier, vararg rows: String): PieceDef {
        val cells = buildList {
            rows.forEachIndexed { r, line ->
                line.forEachIndexed { c, ch ->
                    if (ch == '#') add(CellPos(r, c))
                }
            }
        }
        return PieceDef(id, tier, cells)
    }

    val all: List<PieceDef> = listOf(
        def(0, PieceTier.MICRO, "#"),
        def(1, PieceTier.SMALL, "##"),
        def(2, PieceTier.SMALL, "#", "#"),
        def(3, PieceTier.SMALL, "###"),
        def(4, PieceTier.SMALL, "#", "#", "#"),
        def(5, PieceTier.SMALL, "#.", "##"),
        def(6, PieceTier.SMALL, ".#", "##"),
        def(7, PieceTier.SMALL, "##", "#."),
        def(8, PieceTier.SMALL, "##", ".#"),
        def(9, PieceTier.SMALL, "#.", ".#"),
        def(10, PieceTier.SMALL, ".#", "#."),
        def(11, PieceTier.MEDIUM, "##", "##"),
        def(12, PieceTier.MEDIUM, "####"),
        def(13, PieceTier.MEDIUM, "#", "#", "#", "#"),
        def(14, PieceTier.MEDIUM, "###", ".#."),
        def(15, PieceTier.MEDIUM, ".#.", "###"),
        def(16, PieceTier.MEDIUM, "#.", "##", "#."),
        def(17, PieceTier.MEDIUM, ".#", "##", ".#"),
        def(18, PieceTier.MEDIUM, "##.", ".##"),
        def(19, PieceTier.MEDIUM, ".##", "##."),
        def(20, PieceTier.MEDIUM, "#.", "##", ".#"),
        def(21, PieceTier.MEDIUM, ".#", "##", "#."),
        def(22, PieceTier.LARGE, "#..", "###"),
        def(23, PieceTier.LARGE, "..#", "###"),
        def(24, PieceTier.LARGE, "###", "#.."),
        def(25, PieceTier.LARGE, "###", "..#"),
        def(26, PieceTier.LARGE, "###", "###"),
        def(27, PieceTier.LARGE, "##", "##", "##"),
        def(28, PieceTier.GIANT, "#####"),
        def(29, PieceTier.GIANT, "#", "#", "#", "#", "#"),
        def(30, PieceTier.GIANT, "###", "###", "###"),
        def(31, PieceTier.GIANT, "#..", "#..", "###"),
        def(32, PieceTier.GIANT, "..#", "..#", "###"),
        def(33, PieceTier.GIANT, "###", "#..", "#.."),
        def(34, PieceTier.GIANT, "###", "..#", "..#"),
        def(35, PieceTier.LARGE, "#..", ".#.", "..#"),
        def(36, PieceTier.LARGE, "..#", ".#.", "#..")
    )

    val byId: Map<Int, PieceDef> = all.associateBy { it.id }
    val byTier: Map<PieceTier, List<PieceDef>> = all.groupBy { it.tier }
}
