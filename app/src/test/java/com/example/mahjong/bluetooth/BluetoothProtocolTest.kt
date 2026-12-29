package com.example.mahjong.bluetooth

import com.example.mahjong.game.ClaimAction
import com.example.mahjong.game.TileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BluetoothProtocolTest {

    @Test
    fun encodeAndDecode_claimResponseRoundTrip() {
        val msg = MjMessage.ClaimResponse(
            action = ClaimAction.CHOW,
            chowTiles = listOf(TileType.WAN_2, TileType.WAN_3, TileType.WAN_4)
        )
        val encoded = BluetoothProtocol.encode(msg)
        val decoded = BluetoothProtocol.decode(encoded)
        assertEquals(msg, decoded)
    }

    @Test
    fun decode_invalidReturnsNull() {
        assertNull(BluetoothProtocol.decode("{bad"))
    }
}
