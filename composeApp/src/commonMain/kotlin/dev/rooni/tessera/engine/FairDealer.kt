package dev.rooni.tessera.engine

object FairDealer {
    private val permutations = arrayOf(
        intArrayOf(0, 1, 2),
        intArrayOf(0, 2, 1),
        intArrayOf(1, 0, 2),
        intArrayOf(1, 2, 0),
        intArrayOf(2, 0, 1),
        intArrayOf(2, 1, 0)
    )

    fun buildBag(score: Int, rng: SplitMix64): MutableList<Int> {
        val counts = when {
            score < 1_500 -> mapOf(
                PieceTier.MICRO to 2,
                PieceTier.SMALL to 11,
                PieceTier.MEDIUM to 9,
                PieceTier.LARGE to 4,
                PieceTier.GIANT to 2
            )
            score < 10_000 -> mapOf(
                PieceTier.MICRO to 2,
                PieceTier.SMALL to 9,
                PieceTier.MEDIUM to 10,
                PieceTier.LARGE to 6,
                PieceTier.GIANT to 4
            )
            score < 35_000 -> mapOf(
                PieceTier.MICRO to 1,
                PieceTier.SMALL to 8,
                PieceTier.MEDIUM to 11,
                PieceTier.LARGE to 7,
                PieceTier.GIANT to 5
            )
            else -> mapOf(
                PieceTier.MICRO to 1,
                PieceTier.SMALL to 7,
                PieceTier.MEDIUM to 11,
                PieceTier.LARGE to 8,
                PieceTier.GIANT to 6
            )
        }

        val bag = ArrayList<Int>(36)
        counts.forEach { (tier, targetCount) ->
            val pool = PieceCatalog.byTier[tier].orEmpty().toMutableList()
            rng.shuffle(pool)
            for (i in 0 until targetCount) {
                bag.add(pool[i % pool.size].id)
            }
        }
        rng.shuffle(bag)
        return bag
    }

    fun dealTrio(
        boardMask: Long,
        score: Int,
        bag: MutableList<Int>,
        rng: SplitMix64
    ): List<PieceDef> {
        val occupancy = Bitboard.occupancyRatio(boardMask)
        val maxAttempts = if (occupancy < 0.65f) 5 else 2

        var candidate = drawBalancedThree(score, bag, rng)
        if (isTrioSolvable(boardMask, candidate)) {
            return candidate
        }

        for (attempt in 1 until maxAttempts) {
            bag.addAll(candidate.map { it.id })
            rng.shuffle(bag)
            candidate = drawBalancedThree(score, bag, rng)
            if (isTrioSolvable(boardMask, candidate)) {
                return candidate
            }
        }
        return candidate
    }

    private fun drawBalancedThree(
        score: Int,
        bag: MutableList<Int>,
        rng: SplitMix64
    ): List<PieceDef> {
        val picked = ArrayList<PieceDef>(3)
        var giants = 0

        repeat(3) {
            if (bag.isEmpty()) {
                bag.addAll(buildBag(score, rng))
            }
            var chosenIndex = -1
            for (i in bag.lastIndex downTo 0) {
                val piece = PieceCatalog.byId[bag[i]] ?: continue
                val giantAllowed = piece.tier != PieceTier.GIANT || giants == 0
                val notTripleSame = picked.size < 2 || !(picked[0].id == piece.id && picked[1].id == piece.id)
                if (giantAllowed && notTripleSame) {
                    chosenIndex = i
                    break
                }
            }
            if (chosenIndex == -1) {
                bag.addAll(buildBag(score, rng))
                for (i in bag.lastIndex downTo 0) {
                    val piece = PieceCatalog.byId[bag[i]] ?: continue
                    val giantAllowed = piece.tier != PieceTier.GIANT || giants == 0
                    val notTripleSame = picked.size < 2 || !(picked[0].id == piece.id && picked[1].id == piece.id)
                    if (giantAllowed && notTripleSame) {
                        chosenIndex = i
                        break
                    }
                }
            }
            if (chosenIndex == -1) chosenIndex = bag.lastIndex
            val piece = PieceCatalog.byId[bag.removeAt(chosenIndex)] ?: PieceCatalog.all.first()
            if (piece.tier == PieceTier.GIANT) giants++
            picked.add(piece)
        }
        return picked
    }

    fun isTrioSolvable(boardMask: Long, trio: List<PieceDef>): Boolean {
        if (trio.isEmpty()) return true
        if (trio.size != 3) return trio.all { Bitboard.canFitAnywhere(boardMask, it) }

        for (perm in permutations) {
            if (solveOrder(boardMask, trio[perm[0]], trio[perm[1]], trio[perm[2]])) {
                return true
            }
        }
        return false
    }

    private fun solveOrder(mask: Long, p0: PieceDef, p1: PieceDef, p2: PieceDef): Boolean {
        val maxR0 = Bitboard.SIZE - p0.height
        val maxC0 = Bitboard.SIZE - p0.width
        for (r0 in 0..maxR0) {
            for (c0 in 0..maxC0) {
                if ((mask and p0.shiftedMask(r0, c0)) != 0L) continue
                val m1 = Bitboard.previewClears(mask, p0, r0, c0).nextMask

                val maxR1 = Bitboard.SIZE - p1.height
                val maxC1 = Bitboard.SIZE - p1.width
                for (r1 in 0..maxR1) {
                    for (c1 in 0..maxC1) {
                        if ((m1 and p1.shiftedMask(r1, c1)) != 0L) continue
                        val m2 = Bitboard.previewClears(m1, p1, r1, c1).nextMask
                        if (Bitboard.canFitAnywhere(m2, p2)) {
                            return true
                        }
                    }
                }
            }
        }
        return false
    }
}
