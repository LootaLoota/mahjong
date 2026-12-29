package com.example.mahjong.bluetooth

import com.example.mahjong.game.ClaimAction
import com.example.mahjong.game.Meld
import com.example.mahjong.game.MeldType
import com.example.mahjong.game.PendingClaimOptions
import com.example.mahjong.game.RoundSettlement
import com.example.mahjong.game.SeatPlayer
import com.example.mahjong.game.SeatType
import com.example.mahjong.game.TileType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

sealed interface MjMessage {
    data class Hello(val playerName: String) : MjMessage
    data class ReadyToggle(val ready: Boolean) : MjMessage
    data class LobbySync(
        val seats: List<SeatPlayer>,
        val allowSevenPairs: Boolean
    ) : MjMessage

    data class StateSync(
        val yourSeatIndex: Int,
        val yourHand: List<TileType>,
        val yourClaimOptions: PendingClaimOptions?,
        val canSelfWin: Boolean,
        val concealedKongOptions: List<TileType>,
        val promotedKongOptions: List<TileType>,
        val seats: List<SeatPlayer>,
        val handCounts: List<Int>,
        val meldsPerSeat: List<List<Meld>>,
        val discardsPerSeat: List<List<TileType>>,
        val wallRemaining: Int,
        val dealerSeat: Int,
        val roundNumber: Int,
        val currentTurnSeat: Int,
        val lastDiscardSeat: Int?,
        val lastDiscardTile: TileType?,
        val allowSevenPairs: Boolean,
        val settlement: RoundSettlement?,
        val statusMessage: String?
    ) : MjMessage

    data class DiscardTile(val tile: TileType) : MjMessage
    data class SelfKong(val tile: TileType, val isPromoted: Boolean) : MjMessage
    data object SelfWin : MjMessage
    data class ClaimResponse(
        val action: ClaimAction,
        val chowTiles: List<TileType> = emptyList()
    ) : MjMessage
}

object BluetoothProtocol {

    fun encode(message: MjMessage): String {
        val json = JSONObject()
        when (message) {
            is MjMessage.Hello -> {
                json.put("type", "hello")
                json.put("playerName", message.playerName)
            }
            is MjMessage.ReadyToggle -> {
                json.put("type", "ready_toggle")
                json.put("ready", message.ready)
            }
            is MjMessage.LobbySync -> {
                json.put("type", "lobby_sync")
                json.put("allowSevenPairs", message.allowSevenPairs)
                json.put("seats", encodeSeats(message.seats))
            }
            is MjMessage.StateSync -> {
                json.put("type", "state_sync")
                json.put("yourSeatIndex", message.yourSeatIndex)
                json.put("yourHand", encodeTiles(message.yourHand))
                json.put("yourClaimOptions", message.yourClaimOptions?.let { encodeClaimOptions(it) } ?: JSONObject.NULL)
                json.put("canSelfWin", message.canSelfWin)
                json.put("concealedKongOptions", encodeTiles(message.concealedKongOptions))
                json.put("promotedKongOptions", encodeTiles(message.promotedKongOptions))
                json.put("seats", encodeSeats(message.seats))
                json.put("handCounts", JSONArray(message.handCounts))
                json.put("meldsPerSeat", encodeMeldsPerSeat(message.meldsPerSeat))
                json.put("discardsPerSeat", encodeDiscardsPerSeat(message.discardsPerSeat))
                json.put("wallRemaining", message.wallRemaining)
                json.put("dealerSeat", message.dealerSeat)
                json.put("roundNumber", message.roundNumber)
                json.put("currentTurnSeat", message.currentTurnSeat)
                json.put("lastDiscardSeat", message.lastDiscardSeat ?: JSONObject.NULL)
                json.put("lastDiscardTile", message.lastDiscardTile?.name ?: JSONObject.NULL)
                json.put("allowSevenPairs", message.allowSevenPairs)
                json.put("settlement", message.settlement?.let { encodeSettlement(it) } ?: JSONObject.NULL)
                json.put("statusMessage", message.statusMessage ?: JSONObject.NULL)
            }
            is MjMessage.DiscardTile -> {
                json.put("type", "discard")
                json.put("tile", message.tile.name)
            }
            is MjMessage.SelfKong -> {
                json.put("type", "self_kong")
                json.put("tile", message.tile.name)
                json.put("isPromoted", message.isPromoted)
            }
            MjMessage.SelfWin -> {
                json.put("type", "self_win")
            }
            is MjMessage.ClaimResponse -> {
                json.put("type", "claim_response")
                json.put("action", message.action.name)
                json.put("chowTiles", encodeTiles(message.chowTiles))
            }
        }
        return json.toString()
    }

    fun decode(line: String): MjMessage? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val json = JSONObject(trimmed)
            when (json.optString("type")) {
                "hello" -> MjMessage.Hello(json.optString("playerName", "Guest"))
                "ready_toggle" -> MjMessage.ReadyToggle(json.optBoolean("ready", true))
                "lobby_sync" -> MjMessage.LobbySync(
                    seats = decodeSeats(json.optJSONArray("seats")),
                    allowSevenPairs = json.optBoolean("allowSevenPairs", true)
                )
                "state_sync" -> MjMessage.StateSync(
                    yourSeatIndex = json.getInt("yourSeatIndex"),
                    yourHand = decodeTiles(json.optJSONArray("yourHand")),
                    yourClaimOptions = if (json.isNull("yourClaimOptions")) null else decodeClaimOptions(json.getJSONObject("yourClaimOptions")),
                    canSelfWin = json.optBoolean("canSelfWin", false),
                    concealedKongOptions = decodeTiles(json.optJSONArray("concealedKongOptions")),
                    promotedKongOptions = decodeTiles(json.optJSONArray("promotedKongOptions")),
                    seats = decodeSeats(json.optJSONArray("seats")),
                    handCounts = decodeIntList(json.optJSONArray("handCounts")),
                    meldsPerSeat = decodeMeldsPerSeat(json.optJSONArray("meldsPerSeat")),
                    discardsPerSeat = decodeDiscardsPerSeat(json.optJSONArray("discardsPerSeat")),
                    wallRemaining = json.getInt("wallRemaining"),
                    dealerSeat = json.getInt("dealerSeat"),
                    roundNumber = json.getInt("roundNumber"),
                    currentTurnSeat = json.getInt("currentTurnSeat"),
                    lastDiscardSeat = if (json.isNull("lastDiscardSeat")) null else json.getInt("lastDiscardSeat"),
                    lastDiscardTile = if (json.isNull("lastDiscardTile")) null else TileType.valueOf(json.getString("lastDiscardTile")),
                    allowSevenPairs = json.optBoolean("allowSevenPairs", true),
                    settlement = if (json.isNull("settlement")) null else decodeSettlement(json.getJSONObject("settlement")),
                    statusMessage = if (json.isNull("statusMessage")) null else json.optString("statusMessage")
                )
                "discard" -> MjMessage.DiscardTile(TileType.valueOf(json.getString("tile")))
                "self_kong" -> MjMessage.SelfKong(
                    tile = TileType.valueOf(json.getString("tile")),
                    isPromoted = json.optBoolean("isPromoted", false)
                )
                "self_win" -> MjMessage.SelfWin
                "claim_response" -> MjMessage.ClaimResponse(
                    action = ClaimAction.valueOf(json.getString("action")),
                    chowTiles = decodeTiles(json.optJSONArray("chowTiles"))
                )
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeTiles(tiles: List<TileType>): JSONArray =
        JSONArray().apply { tiles.forEach { put(it.name) } }

    private fun decodeTiles(arr: JSONArray?): List<TileType> {
        if (arr == null) return emptyList()
        return List(arr.length()) { TileType.valueOf(arr.getString(it)) }
    }

    private fun decodeIntList(arr: JSONArray?): List<Int> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.getInt(it) }
    }

    private fun encodeSeats(seats: List<SeatPlayer>): JSONArray {
        val arr = JSONArray()
        for (s in seats) {
            arr.put(
                JSONObject().apply {
                    put("seatIndex", s.seatIndex)
                    put("name", s.name)
                    put("seatType", s.seatType.name)
                    put("peerId", s.peerId ?: JSONObject.NULL)
                    put("score", s.score)
                    put("isReady", s.isReady)
                }
            )
        }
        return arr
    }

    private fun decodeSeats(arr: JSONArray?): List<SeatPlayer> {
        if (arr == null) return emptyList()
        return List(arr.length()) { idx ->
            val obj = arr.getJSONObject(idx)
            SeatPlayer(
                seatIndex = obj.getInt("seatIndex"),
                name = obj.getString("name"),
                seatType = SeatType.valueOf(obj.getString("seatType")),
                peerId = if (obj.isNull("peerId")) null else obj.optString("peerId"),
                score = obj.optInt("score", 0),
                isReady = obj.optBoolean("isReady", true)
            )
        }
    }

    private fun encodeClaimOptions(opt: PendingClaimOptions): JSONObject =
        JSONObject().apply {
            put("discardTile", opt.discardTile.name)
            put("fromSeat", opt.fromSeat)
            put("canWin", opt.canWin)
            put("canKong", opt.canKong)
            put("canPong", opt.canPong)
            val chows = JSONArray()
            for (c in opt.chowOptions) {
                chows.put(encodeTiles(c))
            }
            put("chowOptions", chows)
        }

    private fun decodeClaimOptions(obj: JSONObject): PendingClaimOptions {
        val chowsJson = obj.optJSONArray("chowOptions")
        val chowList = if (chowsJson == null) {
            emptyList()
        } else {
            List(chowsJson.length()) { decodeTiles(chowsJson.getJSONArray(it)) }
        }
        return PendingClaimOptions(
            discardTile = TileType.valueOf(obj.getString("discardTile")),
            fromSeat = obj.getInt("fromSeat"),
            canWin = obj.optBoolean("canWin", false),
            canKong = obj.optBoolean("canKong", false),
            canPong = obj.optBoolean("canPong", false),
            chowOptions = chowList
        )
    }

    private fun encodeMeldsPerSeat(all: List<List<Meld>>): JSONArray {
        val outer = JSONArray()
        for (seatMelds in all) {
            val inner = JSONArray()
            for (m in seatMelds) {
                inner.put(
                    JSONObject().apply {
                        put("type", m.type.name)
                        put("tiles", encodeTiles(m.tiles))
                        put("fromSeat", m.fromSeat ?: JSONObject.NULL)
                    }
                )
            }
            outer.put(inner)
        }
        return outer
    }

    private fun decodeMeldsPerSeat(arr: JSONArray?): List<List<Meld>> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val inner = arr.getJSONArray(i)
            List(inner.length()) { j ->
                val obj = inner.getJSONObject(j)
                Meld(
                    type = MeldType.valueOf(obj.getString("type")),
                    tiles = decodeTiles(obj.optJSONArray("tiles")),
                    fromSeat = if (obj.isNull("fromSeat")) null else obj.getInt("fromSeat")
                )
            }
        }
    }

    private fun encodeDiscardsPerSeat(all: List<List<TileType>>): JSONArray =
        JSONArray().apply { all.forEach { put(encodeTiles(it)) } }

    private fun decodeDiscardsPerSeat(arr: JSONArray?): List<List<TileType>> {
        if (arr == null) return emptyList()
        return List(arr.length()) { decodeTiles(arr.getJSONArray(it)) }
    }

    private fun encodeSettlement(s: RoundSettlement): JSONObject =
        JSONObject().apply {
            put("winnerSeat", s.winnerSeat ?: JSONObject.NULL)
            put("discarderSeat", s.discarderSeat ?: JSONObject.NULL)
            put("isSelfDraw", s.isSelfDraw)
            put("isSevenPairs", s.isSevenPairs)
            put("isAllTriplets", s.isAllTriplets)
            put("kongCount", s.kongCount)
            put("scoreDeltas", JSONArray(s.scoreDeltas))
            put("winningHand", encodeTiles(s.winningHand))
            put("winningMelds", encodeMeldsPerSeat(listOf(s.winningMelds)).getJSONArray(0))
            put("winningTile", s.winningTile?.name ?: JSONObject.NULL)
        }

    private fun decodeSettlement(obj: JSONObject): RoundSettlement {
        val meldsWrap = JSONArray().apply { put(obj.optJSONArray("winningMelds") ?: JSONArray()) }
        return RoundSettlement(
            winnerSeat = if (obj.isNull("winnerSeat")) null else obj.getInt("winnerSeat"),
            discarderSeat = if (obj.isNull("discarderSeat")) null else obj.getInt("discarderSeat"),
            isSelfDraw = obj.optBoolean("isSelfDraw", false),
            isSevenPairs = obj.optBoolean("isSevenPairs", false),
            isAllTriplets = obj.optBoolean("isAllTriplets", false),
            kongCount = obj.optInt("kongCount", 0),
            scoreDeltas = decodeIntList(obj.optJSONArray("scoreDeltas")),
            winningHand = decodeTiles(obj.optJSONArray("winningHand")),
            winningMelds = decodeMeldsPerSeat(meldsWrap).firstOrNull().orEmpty(),
            winningTile = if (obj.isNull("winningTile")) null else TileType.valueOf(obj.getString("winningTile"))
        )
    }
}
