package com.example.mahjong.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WinCheckerTest {

    @Test
    fun standardWinningHand_isDetected() {
        val hand = listOf(
            TileType.WAN_1, TileType.WAN_2, TileType.WAN_3,
            TileType.DOT_4, TileType.DOT_5, TileType.DOT_6,
            TileType.BAM_7, TileType.BAM_8, TileType.BAM_9,
            TileType.WIND_EAST, TileType.WIND_EAST, TileType.WIND_EAST,
            TileType.DRAGON_RED, TileType.DRAGON_RED
        )
        val eval = WinChecker.isWinningHand(hand, emptyList(), allowSevenPairs = true)
        assertNotNull(eval)
        assertEquals(false, eval!!.isSevenPairs)
        assertEquals(false, eval.isAllTriplets)
    }

    @Test
    fun sevenPairs_isDetectedWhenEnabled() {
        val hand = listOf(
            TileType.WAN_1, TileType.WAN_1,
            TileType.WAN_5, TileType.WAN_5,
            TileType.DOT_2, TileType.DOT_2,
            TileType.DOT_8, TileType.DOT_8,
            TileType.BAM_3, TileType.BAM_3,
            TileType.WIND_SOUTH, TileType.WIND_SOUTH,
            TileType.DRAGON_GREEN, TileType.DRAGON_GREEN
        )
        assertNotNull(WinChecker.isWinningHand(hand, emptyList(), allowSevenPairs = true))
        assertNull(WinChecker.isWinningHand(hand, emptyList(), allowSevenPairs = false))
    }

    @Test
    fun deck_has136Tiles() {
        assertEquals(136, TileType.createShuffledDeck().size)
    }
}
