package com.example.mahjong.game

data class WinEvaluation(
    val isSevenPairs: Boolean,
    val isAllTriplets: Boolean
)

object WinChecker {

    fun isWinningHand(
        concealed: List<TileType>,
        melds: List<Meld>,
        allowSevenPairs: Boolean
    ): WinEvaluation? {
        if (concealed.size + melds.size * 3 != 14) return null

        // Check Seven Pairs (no exposed melds allowed)
        if (allowSevenPairs && melds.isEmpty() && concealed.size == 14) {
            val counts = concealed.groupingBy { it }.eachCount()
            if (counts.values.all { it == 2 || it == 4 }) {
                return WinEvaluation(isSevenPairs = true, isAllTriplets = false)
            }
        }

        // Standard 4 melds + 1 pair
        val counts = IntArray(TileType.entries.size)
        for (t in concealed) {
            counts[t.ordinal]++
        }

        for (pairIdx in counts.indices) {
            if (counts[pairIdx] >= 2) {
                counts[pairIdx] -= 2
                val allTripletsResult = canFormMelds(counts, melds)
                counts[pairIdx] += 2
                if (allTripletsResult != null) {
                    return WinEvaluation(
                        isSevenPairs = false,
                        isAllTriplets = allTripletsResult
                    )
                }
            }
        }
        return null
    }

    /**
     * Returns null if cannot form melds; otherwise returns Boolean indicating
     * whether every meld (both concealed and exposed) is a triplet/quad (All-Triplets).
     */
    private fun canFormMelds(counts: IntArray, exposedMelds: List<Meld>): Boolean? {
        val exposedAllTriplets = exposedMelds.all {
            it.type != MeldType.CHOW
        }
        val firstIdx = counts.indexOfFirst { it > 0 }
        if (firstIdx == -1) {
            return exposedAllTriplets
        }

        // Try triplet first
        if (counts[firstIdx] >= 3) {
            counts[firstIdx] -= 3
            val sub = canFormMelds(counts, exposedMelds)
            counts[firstIdx] += 3
            if (sub != null) {
                return sub && exposedAllTriplets
            }
        }

        // Try sequence (t, t+1, t+2)
        val tile = TileType.entries[firstIdx]
        if (tile.isSuited() && tile.rank <= 7) {
            val t2 = tile.shifted(1)
            val t3 = tile.shifted(2)
            if (t2 != null && t3 != null && counts[t2.ordinal] > 0 && counts[t3.ordinal] > 0) {
                counts[firstIdx]--
                counts[t2.ordinal]--
                counts[t3.ordinal]--
                val sub = canFormMelds(counts, exposedMelds)
                counts[firstIdx]++
                counts[t2.ordinal]++
                counts[t3.ordinal]++
                if (sub != null) {
                    return false // Contains a sequence, so not All-Triplets
                }
            }
        }

        return null
    }

    fun getWaitingTiles(
        concealed13: List<TileType>,
        melds: List<Meld>,
        allowSevenPairs: Boolean
    ): List<TileType> {
        if (concealed13.size + melds.size * 3 != 13) return emptyList()
        val waiting = ArrayList<TileType>()
        for (candidate in TileType.entries) {
            val testHand = concealed13 + candidate
            if (isWinningHand(testHand, melds, allowSevenPairs) != null) {
                waiting.add(candidate)
            }
        }
        return waiting
    }

    fun getChowOptions(
        hand: List<TileType>,
        discard: TileType
    ): List<List<TileType>> {
        if (!discard.isSuited()) return emptyList()
        val counts = hand.groupingBy { it }.eachCount()
        val options = ArrayList<List<TileType>>()

        // [d-2, d-1, d]
        val m2 = discard.shifted(-2)
        val m1 = discard.shifted(-1)
        if (m2 != null && m1 != null && (counts[m2] ?: 0) > 0 && (counts[m1] ?: 0) > 0) {
            options.add(listOf(m2, m1, discard))
        }

        // [d-1, d, d+1]
        val p1 = discard.shifted(1)
        if (m1 != null && p1 != null && (counts[m1] ?: 0) > 0 && (counts[p1] ?: 0) > 0) {
            options.add(listOf(m1, discard, p1))
        }

        // [d, d+1, d+2]
        val p2 = discard.shifted(2)
        if (p1 != null && p2 != null && (counts[p1] ?: 0) > 0 && (counts[p2] ?: 0) > 0) {
            options.add(listOf(discard, p1, p2))
        }

        return options
    }

    fun canPong(hand: List<TileType>, discard: TileType): Boolean =
        hand.count { it == discard } >= 2

    fun canExposedKong(hand: List<TileType>, discard: TileType): Boolean =
        hand.count { it == discard } >= 3

    fun getConcealedKongOptions(hand: List<TileType>): List<TileType> =
        hand.groupingBy { it }.eachCount().filterValues { it == 4 }.keys.toList()

    fun getPromotedKongOptions(hand: List<TileType>, melds: List<Meld>): List<TileType> {
        val pongTiles = melds.filter { it.type == MeldType.PONG }.mapNotNull { it.tiles.firstOrNull() }.toSet()
        return hand.filter { it in pongTiles }.distinct()
    }
}
