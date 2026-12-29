package com.example.mahjong.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mahjong.bluetooth.BluetoothPermissionHelper
import com.example.mahjong.bluetooth.BluetoothStarManager
import com.example.mahjong.bluetooth.BtConnectionState
import com.example.mahjong.bluetooth.MjMessage
import com.example.mahjong.bluetooth.PairedDevice
import com.example.mahjong.bluetooth.PeerEvent
import com.example.mahjong.game.ClaimAction
import com.example.mahjong.game.MahjongAi
import com.example.mahjong.game.Meld
import com.example.mahjong.game.MeldType
import com.example.mahjong.game.PendingClaimOptions
import com.example.mahjong.game.RoundSettlement
import com.example.mahjong.game.SeatPlayer
import com.example.mahjong.game.SeatType
import com.example.mahjong.game.TileType
import com.example.mahjong.game.WinChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppMode {
    SOLO_AI,
    BLUETOOTH_HOST,
    BLUETOOTH_GUEST
}

enum class TableStage {
    HOME,
    LOBBY,
    TABLE
}

data class DisconnectedSeatPrompt(
    val seatIndex: Int,
    val playerName: String
)

data class MahjongUiState(
    val stage: TableStage = TableStage.HOME,
    val appMode: AppMode = AppMode.SOLO_AI,
    val seats: List<SeatPlayer> = emptyList(),
    val localSeatIndex: Int = 0,
    val localHand: List<TileType> = emptyList(),
    val handCounts: List<Int> = listOf(13, 13, 13, 13),
    val meldsPerSeat: List<List<Meld>> = List(4) { emptyList() },
    val discardsPerSeat: List<List<TileType>> = List(4) { emptyList() },
    val wallRemaining: Int = 0,
    val dealerSeat: Int = 0,
    val roundNumber: Int = 1,
    val currentTurnSeat: Int = 0,
    val lastDiscardSeat: Int? = null,
    val lastDiscardTile: TileType? = null,
    val selectedTileIndex: Int? = null,
    val pendingClaim: PendingClaimOptions? = null,
    val canSelfWin: Boolean = false,
    val concealedKongOptions: List<TileType> = emptyList(),
    val promotedKongOptions: List<TileType> = emptyList(),
    val waitingTiles: List<TileType> = emptyList(),
    val allowSevenPairs: Boolean = true,
    val showCornerIndex: Boolean = false,
    val settlement: RoundSettlement? = null,
    val statusBanner: String? = null,
    val btState: BtConnectionState = BtConnectionState.Idle,
    val pairedDevices: List<PairedDevice> = emptyList(),
    val hasBluetoothPermission: Boolean = false,
    val disconnectedPrompt: DisconnectedSeatPrompt? = null,
    val hapticPulse: Int = 0
)

class MahjongViewModel(application: Application) : AndroidViewModel(application) {

    private val btManager = BluetoothStarManager(application.applicationContext)
    private var aiJob: Job? = null

    // Server-authoritative state (used in SOLO_AI and BLUETOOTH_HOST)
    private var wall = mutableListOf<TileType>()
    private val serverHands = Array(4) { mutableListOf<TileType>() }
    private val serverMelds = Array(4) { mutableListOf<Meld>() }
    private val serverDiscards = Array(4) { mutableListOf<TileType>() }
    private val pendingClaimsBySeat = mutableMapOf<Int, PendingClaimOptions>()
    private val claimResponsesBySeat = mutableMapOf<Int, Pair<ClaimAction, List<TileType>>>()

    private val _uiState = MutableStateFlow(
        MahjongUiState(
            hasBluetoothPermission = BluetoothPermissionHelper.hasAllPermissions(application)
        )
    )
    val uiState: StateFlow<MahjongUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            btManager.connectionState.collect { conn ->
                _uiState.update { it.copy(btState = conn) }
                if (conn is BtConnectionState.Disconnected || conn is BtConnectionState.Error) {
                    val msg = when (conn) {
                        is BtConnectionState.Disconnected -> conn.reason
                        is BtConnectionState.Error -> conn.message
                        else -> null
                    }
                    _uiState.update { it.copy(statusBanner = msg) }
                }
            }
        }

        viewModelScope.launch {
            btManager.peerEvents.collect { event ->
                when (event) {
                    is PeerEvent.Connected -> {
                        if (_uiState.value.appMode == AppMode.BLUETOOTH_HOST) {
                            assignGuestSeat(event.peerId, event.peerName)
                        }
                    }
                    is PeerEvent.Disconnected -> {
                        if (_uiState.value.appMode == AppMode.BLUETOOTH_HOST) {
                            handleGuestDisconnected(event.peerId, event.peerName)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            btManager.incomingPackets.collect { packet ->
                handleIncomingPacket(packet.senderPeerId, packet.message)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasBluetoothPermission = granted) }
        if (granted) refreshPairedDevices()
    }

    fun refreshPairedDevices() {
        val ctx = getApplication<Application>()
        val granted = BluetoothPermissionHelper.hasAllPermissions(ctx)
        val devices = if (granted) btManager.getPairedDevices() else emptyList()
        _uiState.update { it.copy(hasBluetoothPermission = granted, pairedDevices = devices) }
    }

    fun toggleCornerIndex(enabled: Boolean) {
        _uiState.update { it.copy(showCornerIndex = enabled) }
    }

    fun toggleSevenPairs(enabled: Boolean) {
        _uiState.update { it.copy(allowSevenPairs = enabled) }
        if (_uiState.value.appMode == AppMode.BLUETOOTH_HOST && _uiState.value.stage == TableStage.LOBBY) {
            broadcastLobby()
        }
    }

    fun startSoloVsAi() {
        aiJob?.cancel()
        btManager.disconnectAll()
        val seats = listOf(
            SeatPlayer(0, "You", SeatType.HUMAN),
            SeatPlayer(1, "Bot Right", SeatType.AI),
            SeatPlayer(2, "Bot Top", SeatType.AI),
            SeatPlayer(3, "Bot Left", SeatType.AI)
        )
        _uiState.update {
            it.copy(
                appMode = AppMode.SOLO_AI,
                seats = seats,
                localSeatIndex = 0,
                dealerSeat = 0,
                roundNumber = 1
            )
        }
        startNewRoundOnServer()
    }

    fun openHostLobby() {
        aiJob?.cancel()
        refreshPairedDevices()
        val hostName = btManager.getLocalDeviceName()
        val seats = listOf(
            SeatPlayer(0, "$hostName (Host)", SeatType.HUMAN, BluetoothStarManager.HOST_PEER_ID, isReady = true),
            SeatPlayer(1, "AI Bot 1", SeatType.AI, null, isReady = true),
            SeatPlayer(2, "AI Bot 2", SeatType.AI, null, isReady = true),
            SeatPlayer(3, "AI Bot 3", SeatType.AI, null, isReady = true)
        )
        _uiState.update {
            it.copy(
                stage = TableStage.LOBBY,
                appMode = AppMode.BLUETOOTH_HOST,
                seats = seats,
                localSeatIndex = 0,
                dealerSeat = 0,
                roundNumber = 1,
                statusBanner = null
            )
        }
        btManager.startHosting()
    }

    fun openJoinLobby() {
        aiJob?.cancel()
        refreshPairedDevices()
        _uiState.update {
            it.copy(
                stage = TableStage.LOBBY,
                appMode = AppMode.BLUETOOTH_GUEST,
                seats = emptyList(),
                statusBanner = null
            )
        }
    }

    fun connectToHost(device: PairedDevice) {
        btManager.connectToHost(device)
    }

    fun toggleGuestReady() {
        val state = _uiState.value
        if (state.appMode != AppMode.BLUETOOTH_GUEST) return
        val mySeat = state.seats.getOrNull(state.localSeatIndex) ?: return
        btManager.sendToHost(MjMessage.ReadyToggle(!mySeat.isReady))
    }

    fun startHostedTable() {
        if (_uiState.value.appMode != AppMode.BLUETOOTH_HOST) return
        _uiState.update { it.copy(dealerSeat = 0, roundNumber = 1) }
        startNewRoundOnServer()
    }

    fun returnToHome() {
        aiJob?.cancel()
        btManager.disconnectAll()
        _uiState.update {
            it.copy(
                stage = TableStage.HOME,
                settlement = null,
                statusBanner = null,
                disconnectedPrompt = null
            )
        }
    }

    fun selectOrDiscardTile(index: Int) {
        val state = _uiState.value
        if (state.stage != TableStage.TABLE || state.settlement != null) return
        if (state.currentTurnSeat != state.localSeatIndex) return
        if (state.pendingClaim != null) return
        if (index !in state.localHand.indices) return

        if (state.selectedTileIndex == index) {
            discardSelectedTile()
        } else {
            _uiState.update { it.copy(selectedTileIndex = index) }
        }
    }

    fun discardSelectedTile() {
        val state = _uiState.value
        val idx = state.selectedTileIndex ?: return
        val tile = state.localHand.getOrNull(idx) ?: return
        _uiState.update { it.copy(selectedTileIndex = null, hapticPulse = it.hapticPulse + 1) }

        if (state.appMode == AppMode.BLUETOOTH_GUEST) {
            btManager.sendToHost(MjMessage.DiscardTile(tile))
        } else {
            processDiscardOnServer(state.localSeatIndex, tile)
        }
    }

    fun triggerSelfWin() {
        val state = _uiState.value
        if (!state.canSelfWin || state.settlement != null) return
        if (state.appMode == AppMode.BLUETOOTH_GUEST) {
            btManager.sendToHost(MjMessage.SelfWin)
        } else {
            processSelfWinOnServer(state.localSeatIndex)
        }
    }

    fun triggerSelfKong(tile: TileType, isPromoted: Boolean) {
        val state = _uiState.value
        if (state.settlement != null) return
        if (state.appMode == AppMode.BLUETOOTH_GUEST) {
            btManager.sendToHost(MjMessage.SelfKong(tile, isPromoted))
        } else {
            processSelfKongOnServer(state.localSeatIndex, tile, isPromoted)
        }
    }

    fun submitClaimResponse(action: ClaimAction, chowTiles: List<TileType> = emptyList()) {
        val state = _uiState.value
        if (state.pendingClaim == null) return
        _uiState.update { it.copy(pendingClaim = null, hapticPulse = it.hapticPulse + 1) }

        if (state.appMode == AppMode.BLUETOOTH_GUEST) {
            btManager.sendToHost(MjMessage.ClaimResponse(action, chowTiles))
        } else {
            processClaimResponseOnServer(state.localSeatIndex, action, chowTiles)
        }
    }

    fun startNextRound() {
        val state = _uiState.value
        if (state.appMode == AppMode.BLUETOOTH_GUEST) return
        val settlement = state.settlement
        val nextDealer = if (settlement?.winnerSeat == state.dealerSeat) {
            state.dealerSeat // Dealer stays if winning
        } else {
            (state.dealerSeat + 1) % 4
        }
        _uiState.update {
            it.copy(
                dealerSeat = nextDealer,
                roundNumber = it.roundNumber + 1
            )
        }
        startNewRoundOnServer()
    }

    fun letAiTakeOverDisconnected() {
        val prompt = _uiState.value.disconnectedPrompt ?: return
        val updatedSeats = _uiState.value.seats.map { s ->
            if (s.seatIndex == prompt.seatIndex) {
                s.copy(seatType = SeatType.AI, name = "AI Seat ${s.seatIndex + 1}", peerId = null)
            } else {
                s
            }
        }
        _uiState.update {
            it.copy(
                seats = updatedSeats,
                disconnectedPrompt = null,
                statusBanner = "${prompt.playerName} disconnected. AI bot took over."
            )
        }
        syncAllSeatsFromServer()
        maybeRunAiOnServer()
    }

    fun dismissDisconnectedPrompt() {
        _uiState.update { it.copy(disconnectedPrompt = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    // ---------------- Server-Authoritative Engine ----------------

    private fun startNewRoundOnServer() {
        aiJob?.cancel()
        wall = TileType.createShuffledDeck().toMutableList()
        for (i in 0 until 4) {
            serverHands[i].clear()
            serverMelds[i].clear()
            serverDiscards[i].clear()
        }
        pendingClaimsBySeat.clear()
        claimResponsesBySeat.clear()

        // Deal 13 tiles to each player
        repeat(13) {
            for (s in 0 until 4) {
                serverHands[s].add(wall.removeAt(0))
            }
        }
        // Dealer draws 14th tile
        val dealer = _uiState.value.dealerSeat
        serverHands[dealer].add(wall.removeAt(0))
        for (s in 0 until 4) {
            serverHands[s].sortBy { it.ordinal }
        }

        _uiState.update {
            it.copy(
                stage = TableStage.TABLE,
                currentTurnSeat = dealer,
                lastDiscardSeat = null,
                lastDiscardTile = null,
                selectedTileIndex = null,
                settlement = null,
                statusBanner = "Round ${it.roundNumber} started!"
            )
        }
        syncAllSeatsFromServer()
        maybeRunAiOnServer()
    }

    private fun processDiscardOnServer(seat: Int, tile: TileType) {
        if (!serverHands[seat].remove(tile)) return
        serverHands[seat].sortBy { it.ordinal }
        serverDiscards[seat].add(tile)

        _uiState.update {
            it.copy(
                lastDiscardSeat = seat,
                lastDiscardTile = tile,
                statusBanner = null
            )
        }

        // Check eligible claims from the other 3 seats
        pendingClaimsBySeat.clear()
        claimResponsesBySeat.clear()
        val allowSevenPairs = _uiState.value.allowSevenPairs
        val nextSeat = (seat + 1) % 4

        for (other in 0 until 4) {
            if (other == seat) continue
            val hand = serverHands[other]
            val melds = serverMelds[other]
            val canWin = WinChecker.isWinningHand(hand + tile, melds, allowSevenPairs) != null
            val canKong = WinChecker.canExposedKong(hand, tile)
            val canPong = WinChecker.canPong(hand, tile)
            val chowOpts = if (other == nextSeat) WinChecker.getChowOptions(hand, tile) else emptyList()

            val opts = PendingClaimOptions(
                discardTile = tile,
                fromSeat = seat,
                canWin = canWin,
                canKong = canKong,
                canPong = canPong,
                chowOptions = chowOpts
            )
            if (opts.hasAnyClaim) {
                pendingClaimsBySeat[other] = opts
            }
        }

        if (pendingClaimsBySeat.isEmpty()) {
            advanceDrawOnServer(nextSeat)
            return
        }

        // AI seats respond immediately; human seats are prompted
        val seatsSnapshot = _uiState.value.seats
        for ((otherSeat, opts) in pendingClaimsBySeat) {
            if (seatsSnapshot[otherSeat].seatType == SeatType.AI) {
                val (act, chow) = MahjongAi.decideClaim(
                    serverHands[otherSeat],
                    serverMelds[otherSeat],
                    opts,
                    allowSevenPairs
                )
                claimResponsesBySeat[otherSeat] = act to (chow ?: emptyList())
            }
        }

        syncAllSeatsFromServer()
        tryResolveClaimsOnServer()
    }

    private fun processClaimResponseOnServer(
        seat: Int,
        action: ClaimAction,
        chowTiles: List<TileType>
    ) {
        if (!pendingClaimsBySeat.containsKey(seat)) return
        claimResponsesBySeat[seat] = action to chowTiles
        tryResolveClaimsOnServer()
    }

    private fun tryResolveClaimsOnServer() {
        if (claimResponsesBySeat.size < pendingClaimsBySeat.size) {
            return // Still waiting for another human player
        }

        val discardSeat = _uiState.value.lastDiscardSeat ?: return
        val discardTile = _uiState.value.lastDiscardTile ?: return

        // Priority: WIN > KONG/PONG > CHOW
        val bestEntry = claimResponsesBySeat.entries
            .filter { it.value.first != ClaimAction.PASS }
            .maxByOrNull { it.value.first.priority }

        if (bestEntry == null) {
            pendingClaimsBySeat.clear()
            claimResponsesBySeat.clear()
            advanceDrawOnServer((discardSeat + 1) % 4)
            return
        }

        val claimSeat = bestEntry.key
        val (action, chowTiles) = bestEntry.value
        pendingClaimsBySeat.clear()
        claimResponsesBySeat.clear()

        when (action) {
            ClaimAction.WIN -> {
                val eval = WinChecker.isWinningHand(
                    serverHands[claimSeat] + discardTile,
                    serverMelds[claimSeat],
                    _uiState.value.allowSevenPairs
                ) ?: return
                serverDiscards[discardSeat].removeAt(serverDiscards[discardSeat].lastIndex)
                serverHands[claimSeat].add(discardTile)
                serverHands[claimSeat].sortBy { it.ordinal }
                _uiState.update { it.copy(lastDiscardSeat = null, lastDiscardTile = null) }
                settleWinOnServer(
                    winnerSeat = claimSeat,
                    discarderSeat = discardSeat,
                    isSelfDraw = false,
                    isSevenPairs = eval.isSevenPairs,
                    isAllTriplets = eval.isAllTriplets,
                    winningTile = discardTile
                )
            }
            ClaimAction.KONG -> {
                serverDiscards[discardSeat].removeAt(serverDiscards[discardSeat].lastIndex)
                repeat(3) { serverHands[claimSeat].remove(discardTile) }
                serverMelds[claimSeat].add(
                    Meld(MeldType.KONG_EXPOSED, List(4) { discardTile }, discardSeat)
                )
                _uiState.update {
                    it.copy(
                        currentTurnSeat = claimSeat,
                        lastDiscardSeat = null,
                        lastDiscardTile = null,
                        statusBanner = "${it.seats[claimSeat].name} called Kong!"
                    )
                }
                drawTileForSeatOnServer(claimSeat)
            }
            ClaimAction.PONG -> {
                serverDiscards[discardSeat].removeAt(serverDiscards[discardSeat].lastIndex)
                repeat(2) { serverHands[claimSeat].remove(discardTile) }
                serverMelds[claimSeat].add(
                    Meld(MeldType.PONG, List(3) { discardTile }, discardSeat)
                )
                _uiState.update {
                    it.copy(
                        currentTurnSeat = claimSeat,
                        lastDiscardSeat = null,
                        lastDiscardTile = null,
                        statusBanner = "${it.seats[claimSeat].name} called Pong!"
                    )
                }
                syncAllSeatsFromServer()
                maybeRunAiOnServer()
            }
            ClaimAction.CHOW -> {
                serverDiscards[discardSeat].removeAt(serverDiscards[discardSeat].lastIndex)
                val chosen = chowTiles.ifEmpty {
                    WinChecker.getChowOptions(serverHands[claimSeat], discardTile).firstOrNull().orEmpty()
                }
                for (t in chosen) {
                    if (t != discardTile) {
                        serverHands[claimSeat].remove(t)
                    }
                }
                serverMelds[claimSeat].add(
                    Meld(MeldType.CHOW, chosen.sortedBy { it.ordinal }, discardSeat)
                )
                _uiState.update {
                    it.copy(
                        currentTurnSeat = claimSeat,
                        lastDiscardSeat = null,
                        lastDiscardTile = null,
                        statusBanner = "${it.seats[claimSeat].name} called Chow!"
                    )
                }
                syncAllSeatsFromServer()
                maybeRunAiOnServer()
            }
            ClaimAction.PASS -> Unit
        }
    }

    private fun processSelfWinOnServer(seat: Int) {
        val eval = WinChecker.isWinningHand(
            serverHands[seat],
            serverMelds[seat],
            _uiState.value.allowSevenPairs
        ) ?: return
        settleWinOnServer(
            winnerSeat = seat,
            discarderSeat = null,
            isSelfDraw = true,
            isSevenPairs = eval.isSevenPairs,
            isAllTriplets = eval.isAllTriplets,
            winningTile = serverHands[seat].lastOrNull()
        )
    }

    private fun processSelfKongOnServer(seat: Int, tile: TileType, isPromoted: Boolean) {
        if (isPromoted) {
            val pongIdx = serverMelds[seat].indexOfFirst {
                it.type == MeldType.PONG && it.tiles.firstOrNull() == tile
            }
            if (pongIdx == -1 || !serverHands[seat].remove(tile)) return
            serverMelds[seat][pongIdx] = Meld(MeldType.KONG_PROMOTED, List(4) { tile })
        } else {
            if (serverHands[seat].count { it == tile } < 4) return
            repeat(4) { serverHands[seat].remove(tile) }
            serverMelds[seat].add(Meld(MeldType.KONG_CONCEALED, List(4) { tile }))
        }
        _uiState.update {
            it.copy(statusBanner = "${it.seats[seat].name} declared Kong!")
        }
        drawTileForSeatOnServer(seat)
    }

    private fun advanceDrawOnServer(nextSeat: Int) {
        _uiState.update { it.copy(currentTurnSeat = nextSeat) }
        drawTileForSeatOnServer(nextSeat)
    }

    private fun drawTileForSeatOnServer(seat: Int) {
        if (wall.isEmpty()) {
            // Exhaustive draw
            val settlement = RoundSettlement(
                winnerSeat = null,
                discarderSeat = null,
                isSelfDraw = false,
                isSevenPairs = false,
                isAllTriplets = false,
                kongCount = 0,
                scoreDeltas = listOf(0, 0, 0, 0),
                winningHand = emptyList(),
                winningMelds = emptyList(),
                winningTile = null
            )
            _uiState.update {
                it.copy(
                    settlement = settlement,
                    statusBanner = "Exhaustive Draw — Wall is empty."
                )
            }
            syncAllSeatsFromServer()
            return
        }

        val drawn = wall.removeAt(0)
        serverHands[seat].add(drawn)
        serverHands[seat].sortBy { it.ordinal }
        syncAllSeatsFromServer()
        maybeRunAiOnServer()
    }

    private fun settleWinOnServer(
        winnerSeat: Int,
        discarderSeat: Int?,
        isSelfDraw: Boolean,
        isSevenPairs: Boolean,
        isAllTriplets: Boolean,
        winningTile: TileType?
    ) {
        val kongCount = serverMelds[winnerSeat].count {
            it.type == MeldType.KONG_EXPOSED ||
                it.type == MeldType.KONG_CONCEALED ||
                it.type == MeldType.KONG_PROMOTED
        }
        var points = 2 + kongCount
        if (isSelfDraw) points += 2
        if (isSevenPairs) points *= 2
        if (isAllTriplets) points *= 2

        val deltas = MutableList(4) { 0 }
        if (isSelfDraw) {
            for (s in 0 until 4) {
                if (s == winnerSeat) deltas[s] = points * 3 else deltas[s] = -points
            }
        } else if (discarderSeat != null) {
            deltas[winnerSeat] = points * 2
            deltas[discarderSeat] = -(points * 2)
        }

        val updatedSeats = _uiState.value.seats.mapIndexed { idx, seat ->
            seat.copy(score = seat.score + deltas[idx])
        }

        val settlement = RoundSettlement(
            winnerSeat = winnerSeat,
            discarderSeat = discarderSeat,
            isSelfDraw = isSelfDraw,
            isSevenPairs = isSevenPairs,
            isAllTriplets = isAllTriplets,
            kongCount = kongCount,
            scoreDeltas = deltas,
            winningHand = serverHands[winnerSeat].toList(),
            winningMelds = serverMelds[winnerSeat].toList(),
            winningTile = winningTile
        )

        _uiState.update {
            it.copy(
                seats = updatedSeats,
                settlement = settlement,
                statusBanner = "${updatedSeats[winnerSeat].name} wins!"
            )
        }
        syncAllSeatsFromServer()
    }

    private fun maybeRunAiOnServer() {
        val state = _uiState.value
        if (state.stage != TableStage.TABLE || state.settlement != null) return
        if (state.appMode == AppMode.BLUETOOTH_GUEST) return
        if (pendingClaimsBySeat.isNotEmpty()) return

        val seat = state.currentTurnSeat
        val slot = state.seats.getOrNull(seat) ?: return
        if (slot.seatType != SeatType.AI) return

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            delay(450L)
            val hand = serverHands[seat].toList()
            val melds = serverMelds[seat].toList()
            if (WinChecker.isWinningHand(hand, melds, state.allowSevenPairs) != null) {
                processSelfWinOnServer(seat)
                return@launch
            }
            val cKongs = WinChecker.getConcealedKongOptions(hand)
            if (cKongs.isNotEmpty()) {
                processSelfKongOnServer(seat, cKongs.first(), isPromoted = false)
                return@launch
            }
            val discard = MahjongAi.chooseDiscard(hand, melds, state.allowSevenPairs)
            processDiscardOnServer(seat, discard)
        }
    }

    private fun syncAllSeatsFromServer() {
        val state = _uiState.value
        val handCounts = List(4) { serverHands[it].size }
        val meldsList = List(4) { serverMelds[it].toList() }
        val discardsList = List(4) { serverDiscards[it].toList() }

        // Update local seat (seat 0 on Host/Solo)
        val localSeat = state.localSeatIndex
        val localHand = serverHands[localSeat].toList()
        val localMelds = serverMelds[localSeat].toList()
        val isLocalTurn = state.currentTurnSeat == localSeat && state.settlement == null && pendingClaimsBySeat.isEmpty()

        val waiting = if (localHand.size + localMelds.size * 3 == 13) {
            WinChecker.getWaitingTiles(localHand, localMelds, state.allowSevenPairs)
        } else {
            emptyList()
        }

        _uiState.update {
            it.copy(
                localHand = localHand,
                handCounts = handCounts,
                meldsPerSeat = meldsList,
                discardsPerSeat = discardsList,
                wallRemaining = wall.size,
                pendingClaim = pendingClaimsBySeat[localSeat],
                canSelfWin = isLocalTurn && WinChecker.isWinningHand(localHand, localMelds, it.allowSevenPairs) != null,
                concealedKongOptions = if (isLocalTurn) WinChecker.getConcealedKongOptions(localHand) else emptyList(),
                promotedKongOptions = if (isLocalTurn) WinChecker.getPromotedKongOptions(localHand, localMelds) else emptyList(),
                waitingTiles = waiting
            )
        }

        // Send personalized StateSync to each connected Guest
        if (state.appMode == AppMode.BLUETOOTH_HOST) {
            for (seat in state.seats) {
                val peerId = seat.peerId ?: continue
                if (peerId == BluetoothStarManager.HOST_PEER_ID) continue
                val sIdx = seat.seatIndex
                val sHand = serverHands[sIdx].toList()
                val sMelds = serverMelds[sIdx].toList()
                val isSeatTurn = state.currentTurnSeat == sIdx && state.settlement == null && pendingClaimsBySeat.isEmpty()

                val syncMsg = MjMessage.StateSync(
                    yourSeatIndex = sIdx,
                    yourHand = sHand,
                    yourClaimOptions = pendingClaimsBySeat[sIdx],
                    canSelfWin = isSeatTurn && WinChecker.isWinningHand(sHand, sMelds, state.allowSevenPairs) != null,
                    concealedKongOptions = if (isSeatTurn) WinChecker.getConcealedKongOptions(sHand) else emptyList(),
                    promotedKongOptions = if (isSeatTurn) WinChecker.getPromotedKongOptions(sHand, sMelds) else emptyList(),
                    seats = state.seats,
                    handCounts = handCounts,
                    meldsPerSeat = meldsList,
                    discardsPerSeat = discardsList,
                    wallRemaining = wall.size,
                    dealerSeat = state.dealerSeat,
                    roundNumber = state.roundNumber,
                    currentTurnSeat = state.currentTurnSeat,
                    lastDiscardSeat = state.lastDiscardSeat,
                    lastDiscardTile = state.lastDiscardTile,
                    allowSevenPairs = state.allowSevenPairs,
                    settlement = state.settlement,
                    statusMessage = state.statusBanner
                )
                btManager.sendToPeer(peerId, syncMsg)
            }
        }
    }

    // ---------------- Bluetooth Lobby & Packet Handlers ----------------

    private fun assignGuestSeat(peerId: String, peerName: String) {
        val seats = _uiState.value.seats.toMutableList()
        val aiIdx = seats.indexOfFirst { it.seatType == SeatType.AI }
        if (aiIdx != -1) {
            seats[aiIdx] = seats[aiIdx].copy(
                name = peerName,
                seatType = SeatType.HUMAN,
                peerId = peerId,
                isReady = false
            )
            _uiState.update { it.copy(seats = seats) }
            broadcastLobby()
        }
    }

    private fun handleGuestDisconnected(peerId: String, peerName: String) {
        val state = _uiState.value
        val seatIdx = state.seats.indexOfFirst { it.peerId == peerId }
        if (seatIdx == -1) return

        if (state.stage == TableStage.LOBBY) {
            val updated = state.seats.map { s ->
                if (s.seatIndex == seatIdx) {
                    s.copy(name = "AI Bot $seatIdx", seatType = SeatType.AI, peerId = null, isReady = true)
                } else {
                    s
                }
            }
            _uiState.update { it.copy(seats = updated, statusBanner = "$peerName left the table.") }
            broadcastLobby()
        } else if (state.stage == TableStage.TABLE) {
            _uiState.update {
                it.copy(disconnectedPrompt = DisconnectedSeatPrompt(seatIdx, peerName))
            }
        }
    }

    private fun broadcastLobby() {
        val state = _uiState.value
        btManager.broadcastFromHost(
            MjMessage.LobbySync(state.seats, state.allowSevenPairs)
        )
    }

    private fun handleIncomingPacket(senderPeerId: String, message: MjMessage) {
        val state = _uiState.value
        when (message) {
            is MjMessage.Hello -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val updated = state.seats.map { s ->
                        if (s.peerId == senderPeerId) s.copy(name = message.playerName) else s
                    }
                    _uiState.update { it.copy(seats = updated) }
                    broadcastLobby()
                }
            }
            is MjMessage.ReadyToggle -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val updated = state.seats.map { s ->
                        if (s.peerId == senderPeerId) s.copy(isReady = message.ready) else s
                    }
                    _uiState.update { it.copy(seats = updated) }
                    broadcastLobby()
                }
            }
            is MjMessage.LobbySync -> {
                if (state.appMode == AppMode.BLUETOOTH_GUEST) {
                    val myName = btManager.getLocalDeviceName()
                    val myIdx = message.seats.indexOfFirst {
                        it.seatType == SeatType.HUMAN && it.name == myName && it.peerId != BluetoothStarManager.HOST_PEER_ID
                    }.takeIf { it >= 0 } ?: 1
                    _uiState.update {
                        it.copy(
                            stage = TableStage.LOBBY,
                            seats = message.seats,
                            localSeatIndex = myIdx,
                            allowSevenPairs = message.allowSevenPairs
                        )
                    }
                }
            }
            is MjMessage.StateSync -> {
                if (state.appMode == AppMode.BLUETOOTH_GUEST) {
                    val waiting = if (message.yourHand.size + message.meldsPerSeat.getOrNull(message.yourSeatIndex).orEmpty().size * 3 == 13) {
                        WinChecker.getWaitingTiles(
                            message.yourHand,
                            message.meldsPerSeat.getOrNull(message.yourSeatIndex).orEmpty(),
                            message.allowSevenPairs
                        )
                    } else {
                        emptyList()
                    }
                    _uiState.update {
                        it.copy(
                            stage = TableStage.TABLE,
                            localSeatIndex = message.yourSeatIndex,
                            localHand = message.yourHand,
                            pendingClaim = message.yourClaimOptions,
                            canSelfWin = message.canSelfWin,
                            concealedKongOptions = message.concealedKongOptions,
                            promotedKongOptions = message.promotedKongOptions,
                            seats = message.seats,
                            handCounts = message.handCounts,
                            meldsPerSeat = message.meldsPerSeat,
                            discardsPerSeat = message.discardsPerSeat,
                            wallRemaining = message.wallRemaining,
                            dealerSeat = message.dealerSeat,
                            roundNumber = message.roundNumber,
                            currentTurnSeat = message.currentTurnSeat,
                            lastDiscardSeat = message.lastDiscardSeat,
                            lastDiscardTile = message.lastDiscardTile,
                            allowSevenPairs = message.allowSevenPairs,
                            settlement = message.settlement,
                            statusBanner = message.statusMessage,
                            waitingTiles = waiting,
                            selectedTileIndex = null
                        )
                    }
                }
            }
            is MjMessage.DiscardTile -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val seatIdx = state.seats.indexOfFirst { it.peerId == senderPeerId }
                    if (seatIdx == state.currentTurnSeat) {
                        processDiscardOnServer(seatIdx, message.tile)
                    }
                }
            }
            is MjMessage.SelfKong -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val seatIdx = state.seats.indexOfFirst { it.peerId == senderPeerId }
                    if (seatIdx == state.currentTurnSeat) {
                        processSelfKongOnServer(seatIdx, message.tile, message.isPromoted)
                    }
                }
            }
            MjMessage.SelfWin -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val seatIdx = state.seats.indexOfFirst { it.peerId == senderPeerId }
                    if (seatIdx == state.currentTurnSeat) {
                        processSelfWinOnServer(seatIdx)
                    }
                }
            }
            is MjMessage.ClaimResponse -> {
                if (state.appMode == AppMode.BLUETOOTH_HOST) {
                    val seatIdx = state.seats.indexOfFirst { it.peerId == senderPeerId }
                    if (seatIdx >= 0) {
                        processClaimResponseOnServer(seatIdx, message.action, message.chowTiles)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        aiJob?.cancel()
        btManager.disconnectAll()
    }
}
