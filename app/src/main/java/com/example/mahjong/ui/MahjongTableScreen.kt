package com.example.mahjong.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mahjong.bluetooth.BluetoothPermissionHelper
import com.example.mahjong.bluetooth.BtConnectionState
import com.example.mahjong.game.ClaimAction
import com.example.mahjong.game.Meld
import com.example.mahjong.game.RoundSettlement
import com.example.mahjong.game.SeatPlayer
import com.example.mahjong.game.SeatType
import com.example.mahjong.game.TileType
import com.example.mahjong.ui.theme.FeltGreenCenter
import com.example.mahjong.ui.theme.FeltGreenEdge

@Composable
fun MahjongScreen(
    viewModel: MahjongViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showSettings by remember { mutableStateOf(false) }
    var showScoresDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onPermissionResult(results.values.all { it })
    }

    LaunchedEffect(state.hapticPulse) {
        if (state.hapticPulse > 0) {
            triggerLightVibration(context)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Corner Tile Index", fontSize = 14.sp)
                        Switch(
                            checked = state.showCornerIndex,
                            onCheckedChange = { viewModel.toggleCornerIndex(it) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow Seven Pairs (2×)", fontSize = 14.sp)
                        Switch(
                            checked = state.allowSevenPairs,
                            onCheckedChange = { viewModel.toggleSevenPairs(it) },
                            enabled = state.stage != TableStage.TABLE
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSettings = false }) { Text("Done") }
            }
        )
    }

    if (showScoresDialog) {
        AlertDialog(
            onDismissRequest = { showScoresDialog = false },
            title = { Text("Table Scores") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.seats.forEach { seat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${windLabel(seat.seatIndex, state.dealerSeat)} ${seat.name}", fontWeight = FontWeight.Medium)
                            Text("${seat.score} pts", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showScoresDialog = false }) { Text("Close") }
            }
        )
    }

    val discPrompt = state.disconnectedPrompt
    if (discPrompt != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDisconnectedPrompt() },
            title = { Text("Player Disconnected") },
            text = { Text("${discPrompt.playerName} disconnected. Let an AI bot take over this seat?") },
            confirmButton = {
                Button(onClick = { viewModel.letAiTakeOverDisconnected() }) {
                    Text("Let AI Take Over")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissDisconnectedPrompt() }) {
                    Text("Wait")
                }
            }
        )
    }

    val settlement = state.settlement
    if (settlement != null) {
        SettlementDialog(
            settlement = settlement,
            seats = state.seats,
            dealerSeat = state.dealerSeat,
            isHostOrSolo = state.appMode != AppMode.BLUETOOTH_GUEST,
            showCornerIndex = state.showCornerIndex,
            onNewRound = { viewModel.startNextRound() },
            onBackToMenu = { viewModel.returnToHome() }
        )
    }

    Scaffold(
        containerColor = FeltGreenEdge
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(FeltGreenCenter, FeltGreenEdge)
                    )
                )
                .padding(innerPadding)
        ) {
            when (state.stage) {
                TableStage.HOME -> HomeScreen(
                    onHostTable = { viewModel.openHostLobby() },
                    onJoinTable = { viewModel.openJoinLobby() },
                    onSoloVsAi = { viewModel.startSoloVsAi() },
                    onOpenSettings = { showSettings = true }
                )
                TableStage.LOBBY -> LobbyScreen(
                    state = state,
                    onRequestPermissions = {
                        val perms = BluetoothPermissionHelper.requiredPermissions()
                        if (perms.isNotEmpty()) permissionLauncher.launch(perms) else viewModel.onPermissionResult(true)
                    },
                    onConnectToHost = { viewModel.connectToHost(it) },
                    onToggleReady = { viewModel.toggleGuestReady() },
                    onStartTable = { viewModel.startHostedTable() },
                    onRefreshDevices = { viewModel.refreshPairedDevices() },
                    onBack = { viewModel.returnToHome() }
                )
                TableStage.TABLE -> TableScreen(
                    state = state,
                    onTileClick = { viewModel.selectOrDiscardTile(it) },
                    onDiscardClick = { viewModel.discardSelectedTile() },
                    onWinClick = { viewModel.triggerSelfWin() },
                    onKongClick = { tile, promoted -> viewModel.triggerSelfKong(tile, promoted) },
                    onClaimResponse = { action, chow -> viewModel.submitClaimResponse(action, chow) },
                    onOpenScores = { showScoresDialog = true },
                    onOpenSettings = { showSettings = true },
                    onNewRound = { viewModel.startNextRound() },
                    onMenu = { viewModel.returnToHome() },
                    onDismissBanner = { viewModel.dismissBanner() }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    onHostTable: () -> Unit,
    onJoinTable: () -> Unit,
    onSoloVsAi: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Mahjong: Push & Win",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "4-Player Offline Classic Bluetooth (RFCOMM) & Solo AI • 136 Tiles",
                color = Color(0xFFD5E8DC),
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Settings")
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onSoloVsAi,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Solo vs AI", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onHostTable,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Host Table", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onJoinTable,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Join Table", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LobbyScreen(
    state: MahjongUiState,
    onRequestPermissions: () -> Unit,
    onConnectToHost: (com.example.mahjong.bluetooth.PairedDevice) -> Unit,
    onToggleReady: () -> Unit,
    onStartTable: () -> Unit,
    onRefreshDevices: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.appMode == AppMode.BLUETOOTH_HOST) "Host Table (RFCOMM)" else "Join Table",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
            OutlinedButton(
                onClick = onBack,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text("Back")
            }
        }

        if (!state.hasBluetoothPermission) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bluetooth permissions are required for offline multiplayer.")
                    Button(onClick = onRequestPermissions) {
                        Text("Grant Bluetooth Permission")
                    }
                }
            }
            return@Column
        }

        if (state.appMode == AppMode.BLUETOOTH_HOST) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val connected = (state.btState as? BtConnectionState.Hosting)?.connectedPhones ?: 1
                        Text("Bluetooth $connected/4 Connected", fontWeight = FontWeight.Bold)
                        state.seats.forEach { seat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Seat ${seat.seatIndex + 1}: ${seat.name}", fontSize = 14.sp)
                                Text(
                                    text = if (seat.seatType == SeatType.AI) "AI Bot" else if (seat.isReady) "Ready" else "Waiting",
                                    fontSize = 12.sp,
                                    color = if (seat.isReady) Color(0xFF1B7A3E) else Color.Gray
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.width(210.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Empty seats are automatically filled with AI bots.",
                        color = Color(0xFFD5E8DC),
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = onStartTable,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text("New Round", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            when (val conn = state.btState) {
                is BtConnectionState.Connecting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                        Text("Connecting to ${conn.targetName}...", color = Color.White)
                    }
                }
                is BtConnectionState.ConnectedAsGuest -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Connected to ${conn.hostName} • Waiting for Host to start", fontWeight = FontWeight.SemiBold)
                            state.seats.forEach { seat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Seat ${seat.seatIndex + 1}: ${seat.name}")
                                    Text(if (seat.isReady) "Ready" else "Waiting")
                                }
                            }
                        }
                    }
                    val mySeat = state.seats.getOrNull(state.localSeatIndex)
                    Button(onClick = onToggleReady, modifier = Modifier.height(48.dp)) {
                        Text(if (mySeat?.isReady == true) "Ready (Tap to Unready)" else "Tap When Ready")
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Paired Devices (pair with Host in Settings first):", color = Color.White, fontSize = 13.sp)
                        TextButton(onClick = onRefreshDevices) { Text("Refresh", color = Color.White) }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.pairedDevices) { device ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White)
                                    .clickable { onConnectToHost(device) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(device.name, fontWeight = FontWeight.Medium)
                                Text("Connect", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableScreen(
    state: MahjongUiState,
    onTileClick: (Int) -> Unit,
    onDiscardClick: () -> Unit,
    onWinClick: () -> Unit,
    onKongClick: (TileType, Boolean) -> Unit,
    onClaimResponse: (ClaimAction, List<TileType>) -> Unit,
    onOpenScores: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewRound: () -> Unit,
    onMenu: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val me = state.localSeatIndex
    val right = (me + 1) % 4
    val top = (me + 2) % 4
    val left = (me + 3) % 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Top HUD + Top Opponent
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "R${state.roundNumber} • Wall: ${state.wallRemaining}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                if (state.appMode != AppMode.SOLO_AI) {
                    val btCount = state.seats.count { it.seatType == SeatType.HUMAN }
                    Text("• Bluetooth $btCount/4", color = Color(0xFFA5D6A7), fontSize = 12.sp)
                }
            }

            OpponentBadge(
                seat = state.seats.getOrNull(top),
                handCount = state.handCounts.getOrElse(top) { 0 },
                isCurrentTurn = state.currentTurnSeat == top,
                isDealer = state.dealerSeat == top,
                melds = state.meldsPerSeat.getOrElse(top) { emptyList() },
                showCornerIndex = state.showCornerIndex
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Scores",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x33FFFFFF))
                        .clickable { onOpenScores() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                if (state.appMode != AppMode.BLUETOOTH_GUEST) {
                    Text(
                        text = "New Round",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x33FFFFFF))
                            .clickable { onNewRound() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "Menu",
                    color = Color(0xFFFFCDD2),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x33FFCDD2))
                        .clickable { onMenu() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Middle: Left Opponent | Center Discard Pools (Left | Top+You | Right) | Right Opponent
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(96.dp), contentAlignment = Alignment.CenterStart) {
                OpponentBadge(
                    seat = state.seats.getOrNull(left),
                    handCount = state.handCounts.getOrElse(left) { 0 },
                    isCurrentTurn = state.currentTurnSeat == left,
                    isDealer = state.dealerSeat == left,
                    melds = state.meldsPerSeat.getOrElse(left) { emptyList() },
                    showCornerIndex = state.showCornerIndex
                )
            }

            // Center Discard Pools: 3-column layout so Left & Right get full height and Top & You split cleanly
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x33000000))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left seat discard river (full vertical height)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        DiscardRiverGrid(
                            label = state.seats.getOrNull(left)?.name ?: "Left",
                            discards = state.discardsPerSeat.getOrElse(left) { emptyList() },
                            isLatestSeat = (state.lastDiscardSeat == left),
                            lastDiscardTile = state.lastDiscardTile,
                            showCornerIndex = state.showCornerIndex
                        )
                    }

                    // Center column: Top seat river above Bottom (You) seat river
                    Column(
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            DiscardRiverGrid(
                                label = state.seats.getOrNull(top)?.name ?: "Top",
                                discards = state.discardsPerSeat.getOrElse(top) { emptyList() },
                                isLatestSeat = (state.lastDiscardSeat == top),
                                lastDiscardTile = state.lastDiscardTile,
                                showCornerIndex = state.showCornerIndex
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            DiscardRiverGrid(
                                label = state.seats.getOrNull(me)?.name ?: "You",
                                discards = state.discardsPerSeat.getOrElse(me) { emptyList() },
                                isLatestSeat = (state.lastDiscardSeat == me),
                                lastDiscardTile = state.lastDiscardTile,
                                showCornerIndex = state.showCornerIndex
                            )
                        }
                    }

                    // Right seat discard river (full vertical height)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        DiscardRiverGrid(
                            label = state.seats.getOrNull(right)?.name ?: "Right",
                            discards = state.discardsPerSeat.getOrElse(right) { emptyList() },
                            isLatestSeat = (state.lastDiscardSeat == right),
                            lastDiscardTile = state.lastDiscardTile,
                            showCornerIndex = state.showCornerIndex
                        )
                    }
                }

                // Compact Waiting hint & status banner
                if (state.waitingTiles.isNotEmpty() || state.statusBanner != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.waitingTiles.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xAA000000))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text("Waiting:", color = Color(0xFFFFD54F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                state.waitingTiles.take(5).forEach { wt ->
                                    MahjongTileView(
                                        tile = wt,
                                        width = 16.dp,
                                        height = 22.dp,
                                        showCornerIndex = state.showCornerIndex
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (state.statusBanner != null) {
                            Text(
                                text = state.statusBanner,
                                color = Color(0xFFFFF59D),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { onDismissBanner() }
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.width(96.dp), contentAlignment = Alignment.CenterEnd) {
                OpponentBadge(
                    seat = state.seats.getOrNull(right),
                    handCount = state.handCounts.getOrElse(right) { 0 },
                    isCurrentTurn = state.currentTurnSeat == right,
                    isDealer = state.dealerSeat == right,
                    melds = state.meldsPerSeat.getOrElse(right) { emptyList() },
                    showCornerIndex = state.showCornerIndex
                )
            }
        }

        // Action Bar (Chow / Pong / Kong / Win / Pass / Discard)
        ActionStrip(
            state = state,
            onDiscard = onDiscardClick,
            onWin = onWinClick,
            onKong = onKongClick,
            onClaimResponse = onClaimResponse
        )

        // Bottom: My Exposed Melds + My Interactive 13/14-tile Hand (dynamically sized to full width)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 1.dp)
        ) {
            val myMelds = state.meldsPerSeat.getOrElse(me) { emptyList() }
            val meldTileCount = myMelds.sumOf { it.tiles.size }
            val totalUnits = state.localHand.size.coerceAtLeast(13) + meldTileCount * 0.72f
            val tileW = ((maxWidth - 32.dp) / (totalUnits + 0.5f)).coerceIn(34.dp, 56.dp)
            val tileH = tileW * 1.38f
            val meldW = (tileW * 0.72f).coerceIn(24.dp, 36.dp)
            val meldH = meldW * 1.38f

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Bottom
            ) {
                if (myMelds.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        myMelds.forEach { meld ->
                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                meld.tiles.forEach { t ->
                                    MahjongTileView(
                                        tile = t,
                                        width = meldW,
                                        height = meldH,
                                        showCornerIndex = state.showCornerIndex
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
                ) {
                    state.localHand.forEachIndexed { idx, tile ->
                        MahjongTileView(
                            tile = tile,
                            width = tileW,
                            height = tileH,
                            selected = state.selectedTileIndex == idx,
                            showCornerIndex = state.showCornerIndex,
                            onClick = { onTileClick(idx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscardRiverGrid(
    label: String,
    discards: List<TileType>,
    isLatestSeat: Boolean,
    lastDiscardTile: TileType?,
    showCornerIndex: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "latestDiscardPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .background(Color(0x22000000), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = Color(0xCCFFFFFF),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (discards.isEmpty()) {
            Spacer(modifier = Modifier.height(22.dp))
        } else {
            val rows = discards.chunked(6)
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(top = 5.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                rows.forEachIndexed { rowIdx, rowTiles ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        rowTiles.forEachIndexed { colIdx, tile ->
                            val flatIndex = rowIdx * 6 + colIdx
                            val isLatest = isLatestSeat &&
                                flatIndex == discards.lastIndex &&
                                tile == lastDiscardTile

                            Box(
                                modifier = Modifier
                                    .zIndex(if (isLatest) 2f else 0f)
                                    .then(
                                        if (isLatest) {
                                            Modifier.graphicsLayer {
                                                scaleX = 1.15f
                                                scaleY = 1.15f
                                            }
                                        } else {
                                            Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                MahjongTileView(
                                    tile = tile,
                                    width = 23.dp,
                                    height = 32.dp,
                                    highlighted = isLatest,
                                    showCornerIndex = showCornerIndex
                                )
                                if (isLatest) {
                                    Box(
                                        modifier = Modifier
                                            .offset(y = (-6).dp)
                                            .graphicsLayer {
                                                scaleX = pulseScale
                                                scaleY = pulseScale
                                            }
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFFCA28))
                                            .border(1.dp, Color(0xFF5D4037), CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpponentBadge(
    seat: SeatPlayer?,
    handCount: Int,
    isCurrentTurn: Boolean,
    isDealer: Boolean,
    melds: List<Meld>,
    showCornerIndex: Boolean
) {
    if (seat == null) return
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrentTurn) Color(0x55FFD54F) else Color(0x44000000))
            .border(
                width = if (isCurrentTurn) 1.5.dp else 0.dp,
                color = if (isCurrentTurn) Color(0xFFFFD54F) else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "${if (isDealer) "★ " else ""}${seat.name}",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Tiles: $handCount • ${seat.score}p",
            color = Color(0xFFD5E8DC),
            fontSize = 10.sp
        )
        if (melds.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                melds.take(2).forEach { m ->
                    m.tiles.take(3).forEach { t ->
                        MahjongTileView(tile = t, width = 18.dp, height = 25.dp, showCornerIndex = showCornerIndex)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionStrip(
    state: MahjongUiState,
    onDiscard: () -> Unit,
    onWin: () -> Unit,
    onKong: (TileType, Boolean) -> Unit,
    onClaimResponse: (ClaimAction, List<TileType>) -> Unit
) {
    val claim = state.pendingClaim
    val isMyTurn = state.currentTurnSeat == state.localSeatIndex && state.settlement == null

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (claim != null) {
            if (claim.canWin) {
                Button(
                    onClick = { onClaimResponse(ClaimAction.WIN, emptyList()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                ) { Text("Win") }
            }
            if (claim.canKong) {
                Button(onClick = { onClaimResponse(ClaimAction.KONG, emptyList()) }) { Text("Kong") }
            }
            if (claim.canPong) {
                Button(onClick = { onClaimResponse(ClaimAction.PONG, emptyList()) }) { Text("Pong") }
            }
            claim.chowOptions.forEach { opt ->
                FilledTonalButton(onClick = { onClaimResponse(ClaimAction.CHOW, opt) }) {
                    Text("Chow (${opt.joinToString("") { it.rank.toString() }})")
                }
            }
            OutlinedButton(
                onClick = { onClaimResponse(ClaimAction.PASS, emptyList()) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) { Text("Pass") }
        } else if (isMyTurn) {
            if (state.canSelfWin) {
                Button(
                    onClick = onWin,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                ) { Text("Win") }
            }
            state.concealedKongOptions.forEach { k ->
                Button(onClick = { onKong(k, false) }) { Text("Kong (${k.shortLabel})") }
            }
            state.promotedKongOptions.forEach { k ->
                Button(onClick = { onKong(k, true) }) { Text("Kong (${k.shortLabel})") }
            }
            if (state.selectedTileIndex != null) {
                Button(onClick = onDiscard) { Text("Discard") }
            } else {
                Text(
                    text = "Your Turn — Tap a tile twice to discard",
                    color = Color(0xFFFFF59D),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            val turnName = state.seats.getOrNull(state.currentTurnSeat)?.name ?: ""
            Text(
                text = if (state.settlement == null) "Waiting for $turnName..." else "Round Complete",
                color = Color(0xFFD5E8DC),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun SettlementDialog(
    settlement: RoundSettlement,
    seats: List<SeatPlayer>,
    dealerSeat: Int,
    isHostOrSolo: Boolean,
    showCornerIndex: Boolean,
    onNewRound: () -> Unit,
    onBackToMenu: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        title = {
            val winner = settlement.winnerSeat?.let { seats.getOrNull(it)?.name }
            Text(if (winner != null) "$winner Wins!" else "Exhaustive Draw")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settlement.winnerSeat != null) {
                    val tags = buildList {
                        add(if (settlement.isSelfDraw) "Self-Draw (+2)" else "Discard Win")
                        if (settlement.kongCount > 0) add("Kong ×${settlement.kongCount}")
                        if (settlement.isSevenPairs) add("Seven Pairs (2×)")
                        if (settlement.isAllTriplets) add("All-Triplets (2×)")
                    }
                    Text(tags.joinToString(" • "), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        settlement.winningHand.forEach { t ->
                            MahjongTileView(tile = t, width = 22.dp, height = 31.dp, showCornerIndex = showCornerIndex)
                        }
                    }
                }

                seats.forEachIndexed { idx, seat ->
                    val delta = settlement.scoreDeltas.getOrElse(idx) { 0 }
                    val sign = if (delta > 0) "+$delta" else "$delta"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${windLabel(idx, dealerSeat)} ${seat.name}", fontSize = 13.sp)
                        Text("$sign  (${seat.score} pts)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (isHostOrSolo) {
                Button(onClick = onNewRound) { Text("New Round") }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onBackToMenu) { Text("Menu") }
        }
    )
}

private fun windLabel(seatIdx: Int, dealerSeat: Int): String {
    val offset = (seatIdx - dealerSeat + 4) % 4
    return when (offset) {
        0 -> "[E]"
        1 -> "[S]"
        2 -> "[W]"
        else -> "[N]"
    }
}

private fun triggerLightVibration(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    vibrator?.vibrate(VibrationEffect.createOneShot(16L, VibrationEffect.DEFAULT_AMPLITUDE))
}
