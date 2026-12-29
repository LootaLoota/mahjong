package com.example.mahjong.game

enum class TileSuit {
    WAN,
    DOT,
    BAM,
    WIND,
    DRAGON
}

enum class TileType(
    val suit: TileSuit,
    val rank: Int, // 1..9 for suited, 1..4 for winds, 1..3 for dragons
    val shortLabel: String,
    val displayName: String
) {
    WAN_1(TileSuit.WAN, 1, "1W", "1 Character"),
    WAN_2(TileSuit.WAN, 2, "2W", "2 Character"),
    WAN_3(TileSuit.WAN, 3, "3W", "3 Character"),
    WAN_4(TileSuit.WAN, 4, "4W", "4 Character"),
    WAN_5(TileSuit.WAN, 5, "5W", "5 Character"),
    WAN_6(TileSuit.WAN, 6, "6W", "6 Character"),
    WAN_7(TileSuit.WAN, 7, "7W", "7 Character"),
    WAN_8(TileSuit.WAN, 8, "8W", "8 Character"),
    WAN_9(TileSuit.WAN, 9, "9W", "9 Character"),

    DOT_1(TileSuit.DOT, 1, "1D", "1 Dot"),
    DOT_2(TileSuit.DOT, 2, "2D", "2 Dot"),
    DOT_3(TileSuit.DOT, 3, "3D", "3 Dot"),
    DOT_4(TileSuit.DOT, 4, "4D", "4 Dot"),
    DOT_5(TileSuit.DOT, 5, "5D", "5 Dot"),
    DOT_6(TileSuit.DOT, 6, "6D", "6 Dot"),
    DOT_7(TileSuit.DOT, 7, "7D", "7 Dot"),
    DOT_8(TileSuit.DOT, 8, "8D", "8 Dot"),
    DOT_9(TileSuit.DOT, 9, "9D", "9 Dot"),

    BAM_1(TileSuit.BAM, 1, "1B", "1 Bamboo"),
    BAM_2(TileSuit.BAM, 2, "2B", "2 Bamboo"),
    BAM_3(TileSuit.BAM, 3, "3B", "3 Bamboo"),
    BAM_4(TileSuit.BAM, 4, "4B", "4 Bamboo"),
    BAM_5(TileSuit.BAM, 5, "5B", "5 Bamboo"),
    BAM_6(TileSuit.BAM, 6, "6B", "6 Bamboo"),
    BAM_7(TileSuit.BAM, 7, "7B", "7 Bamboo"),
    BAM_8(TileSuit.BAM, 8, "8B", "8 Bamboo"),
    BAM_9(TileSuit.BAM, 9, "9B", "9 Bamboo"),

    WIND_EAST(TileSuit.WIND, 1, "E", "East Wind"),
    WIND_SOUTH(TileSuit.WIND, 2, "S", "South Wind"),
    WIND_WEST(TileSuit.WIND, 3, "W", "West Wind"),
    WIND_NORTH(TileSuit.WIND, 4, "N", "North Wind"),

    DRAGON_RED(TileSuit.DRAGON, 1, "R", "Red Dragon"),
    DRAGON_GREEN(TileSuit.DRAGON, 2, "G", "Green Dragon"),
    DRAGON_WHITE(TileSuit.DRAGON, 3, "Wh", "White Dragon");

    fun isSuited(): Boolean =
        suit == TileSuit.WAN || suit == TileSuit.DOT || suit == TileSuit.BAM

    fun shifted(delta: Int): TileType? {
        if (!isSuited()) return null
        val targetRank = rank + delta
        if (targetRank !in 1..9) return null
        return entries.firstOrNull { it.suit == suit && it.rank == targetRank }
    }

    companion object {
        fun createShuffledDeck(): List<TileType> {
            val deck = ArrayList<TileType>(136)
            for (type in entries) {
                repeat(4) { deck.add(type) }
            }
            deck.shuffle()
            return deck
        }
    }
}

enum class MeldType {
    CHOW,
    PONG,
    KONG_EXPOSED,
    KONG_CONCEALED,
    KONG_PROMOTED
}

data class Meld(
    val type: MeldType,
    val tiles: List<TileType>,
    val fromSeat: Int? = null
)

enum class ClaimAction(val priority: Int) {
    PASS(0),
    CHOW(1),
    PONG(2),
    KONG(2),
    WIN(3)
}

enum class SeatType {
    HUMAN,
    AI
}

data class SeatPlayer(
    val seatIndex: Int,
    val name: String,
    val seatType: SeatType,
    val peerId: String? = null,
    val score: Int = 0,
    val isReady: Boolean = true
)

data class PendingClaimOptions(
    val discardTile: TileType,
    val fromSeat: Int,
    val canWin: Boolean,
    val canKong: Boolean,
    val canPong: Boolean,
    val chowOptions: List<List<TileType>>
) {
    val hasAnyClaim: Boolean
        get() = canWin || canKong || canPong || chowOptions.isNotEmpty()
}

data class RoundSettlement(
    val winnerSeat: Int?, // null for exhaustive draw
    val discarderSeat: Int?, // null for self-draw or draw
    val isSelfDraw: Boolean,
    val isSevenPairs: Boolean,
    val isAllTriplets: Boolean,
    val kongCount: Int,
    val scoreDeltas: List<Int>,
    val winningHand: List<TileType>,
    val winningMelds: List<Meld>,
    val winningTile: TileType?
)
