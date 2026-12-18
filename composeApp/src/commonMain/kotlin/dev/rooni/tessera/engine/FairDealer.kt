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
        if (bag.size < 3) {
            bag.addAll(buildBag(score, rng))
        }

        var candidate = drawBalancedThree(score, bag, rng)
        if (isTrioSolvable(boardMask, candidate)) {
            return candidate
        }

        val maxRandomAttempts = 24
        for (attempt in 1 until maxRandomAttempts) {
            bag.addAll(candidate.map { it.id })
            rng.shuffle(bag)
            candidate = drawBalancedThree(score, bag, rng)
            if (isTrioSolvable(boardMask, candidate)) {
                return candidate
            }
        }

        bag.addAll(candidate.map { it.id })
        rng.shuffle(bag)
        val rescued = findSolvableTrioFromBag(boardMask, bag, rng)
        if (rescued != null) {
            return rescued
        }

        return drawBalancedThree(score, bag, rng)
    }

    private fun findSolvableTrioFromBag(
        boardMask: Long,
        bag: MutableList<Int>,
        rng: SplitMix64
    ): List<PieceDef>? {
        val distinctIds = bag.distinct().toMutableList()
        rng.shuffle(distinctIds)
        val pool = distinctIds.mapNotNull { PieceCatalog.byId[it] }
        if (pool.isEmpty()) return null

        val fittingFirst = pool.filter { Bitboard.canFitAnywhere(boardMask, it) }
        if (fittingFirst.isEmpty()) return null

        val freq = HashMap<Int, Int>(pool.size)
        for (id in bag) {
            freq[id] = (freq[id] ?: 0) + 1
        }

        for (p0 in fittingFirst) {
            val c0 = freq[p0.id] ?: 0
            if (c0 <= 0) continue
            val g0 = if (p0.tier == PieceTier.GIANT) 1 else 0

            val maxR0 = Bitboard.SIZE - p0.height
            val maxC0 = Bitboard.SIZE - p0.width
            var m1Sample = -1L
            outer0@ for (r0 in 0..maxR0) {
                for (c0pos in 0..maxC0) {
                    val sm0 = p0.shiftedMask(r0, c0pos)
                    if ((boardMask and sm0) != 0L) continue
                    val nextM1 = Bitboard.placeAndClearMask(boardMask, sm0)
                    if (nextM1.countOneBits() < boardMask.countOneBits() + p0.cellCount) {
                        m1Sample = nextM1
                        break@outer0
                    }
                    if (m1Sample == -1L) m1Sample = nextM1
                }
            }
            if (m1Sample == -1L) continue

            for (p1 in pool) {
                val c1 = (freq[p1.id] ?: 0) - (if (p1.id == p0.id) 1 else 0)
                if (c1 <= 0) continue
                val g1 = g0 + if (p1.tier == PieceTier.GIANT) 1 else 0
                if (g1 > 1) continue
                if (!Bitboard.canFitAnywhere(m1Sample, p1)) continue

                for (p2 in pool) {
                    val used = (if (p2.id == p0.id) 1 else 0) + (if (p2.id == p1.id) 1 else 0)
                    if ((freq[p2.id] ?: 0) - used <= 0) continue
                    if (p0.id == p1.id && p1.id == p2.id) continue
                    if (g1 + (if (p2.tier == PieceTier.GIANT) 1 else 0) > 1) continue

                    val trio = listOf(p0, p1, p2)
                    if (solveOrder(boardMask, p0, p1, p2)) {
                        for (piece in trio) {
                            val idx = bag.indexOf(piece.id)
                            if (idx >= 0) bag.removeAt(idx)
                        }
                        val shuffled = trio.toMutableList()
                        rng.shuffle(shuffled)
                        return shuffled
                    }
                }
            }
        }
        return null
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
        val maxR1 = Bitboard.SIZE - p1.height
        val maxC1 = Bitboard.SIZE - p1.width

        for (r0 in 0..maxR0) {
            for (c0 in 0..maxC0) {
                val sm0 = p0.shiftedMask(r0, c0)
                if ((mask and sm0) != 0L) continue
                val m1 = Bitboard.placeAndClearMask(mask, sm0)

                for (r1 in 0..maxR1) {
                    for (c1 in 0..maxC1) {
                        val sm1 = p1.shiftedMask(r1, c1)
                        if ((m1 and sm1) != 0L) continue
                        val m2 = Bitboard.placeAndClearMask(m1, sm1)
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
