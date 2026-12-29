package com.example.mahjong.game

object MahjongAi {

    fun chooseDiscard(
        hand: List<TileType>,
        melds: List<Meld>,
        allowSevenPairs: Boolean
    ): TileType {
        if (hand.size <= 1) return hand.first()

        var bestDiscard = hand.first()
        var bestScore = Double.NEGATIVE_INFINITY

        val distinctCandidates = hand.distinct()
        for (candidate in distinctCandidates) {
            val remaining = hand.toMutableList().apply { remove(candidate) }
            val waitingCount = WinChecker.getWaitingTiles(remaining, melds, allowSevenPairs).size
            val structureScore = evaluateHandStructure(remaining) + waitingCount * 25.0
            if (structureScore > bestScore) {
                bestScore = structureScore
                bestDiscard = candidate
            }
        }
        return bestDiscard
    }

    fun decideClaim(
        hand: List<TileType>,
        melds: List<Meld>,
        options: PendingClaimOptions,
        allowSevenPairs: Boolean
    ): Pair<ClaimAction, List<TileType>?> {
        if (options.canWin) {
            return ClaimAction.WIN to null
        }
        if (options.canKong) {
            return ClaimAction.KONG to null
        }
        if (options.canPong) {
            return ClaimAction.PONG to null
        }
        if (options.chowOptions.isNotEmpty()) {
            // Chow if hand doesn't lose pairs/triplets unnecessarily
            val currentScore = evaluateHandStructure(hand)
            val chosen = options.chowOptions.first()
            val afterHand = hand.toMutableList()
            for (t in chosen) {
                if (t != options.discardTile) {
                    afterHand.remove(t)
                }
            }
            if (evaluateHandStructure(afterHand) + 12.0 >= currentScore) {
                return ClaimAction.CHOW to chosen
            }
        }
        return ClaimAction.PASS to null
    }

    private fun evaluateHandStructure(hand: List<TileType>): Double {
        val counts = IntArray(TileType.entries.size)
        for (t in hand) {
            counts[t.ordinal]++
        }

        var score = 0.0
        for (i in counts.indices) {
            val c = counts[i]
            if (c == 0) continue
            val tile = TileType.entries[i]

            when (c) {
                2 -> score += 10.0
                3 -> score += 26.0
                4 -> score += 28.0
            }

            if (tile.isSuited()) {
                val n1 = tile.shifted(1)
                val n2 = tile.shifted(2)
                if (n1 != null && counts[n1.ordinal] > 0) {
                    score += 7.0
                }
                if (n2 != null && counts[n2.ordinal] > 0) {
                    score += 3.5
                }
                if (tile.rank in 3..7) {
                    score += 1.5
                }
            } else {
                if (c == 1) score -= 3.0 // isolated honor tile
            }
        }
        return score
    }
}
