package com.example.mahjong.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class PairedDevice(
    val name: String,
    val address: String
)

data class IncomingPacket(
    val senderPeerId: String,
    val message: MjMessage
)

sealed interface PeerEvent {
    data class Connected(val peerId: String, val peerName: String) : PeerEvent
    data class Disconnected(val peerId: String, val peerName: String) : PeerEvent
}

sealed interface BtConnectionState {
    data object Idle : BtConnectionState
    data class Hosting(val localName: String, val connectedPhones: Int) : BtConnectionState
    data class Connecting(val targetName: String) : BtConnectionState
    data class ConnectedAsGuest(val hostName: String, val localName: String) : BtConnectionState
    data class Disconnected(val reason: String) : BtConnectionState
    data class Error(val message: String) : BtConnectionState
}

class BluetoothStarManager(private val context: Context) {

    companion object {
        private const val SERVICE_NAME = "MahjongRFCOMM"
        private val APP_UUID: UUID = UUID.fromString("b7e3d210-8c4f-4a21-9e66-42d0f8e32200")
        const val MAX_GUESTS = 3
        const val HOST_PEER_ID = "host"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter
    }

    private val _connectionState = MutableStateFlow<BtConnectionState>(BtConnectionState.Idle)
    val connectionState: StateFlow<BtConnectionState> = _connectionState.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<IncomingPacket>(extraBufferCapacity = 64)
    val incomingPackets: SharedFlow<IncomingPacket> = _incomingPackets.asSharedFlow()

    private val _peerEvents = MutableSharedFlow<PeerEvent>(extraBufferCapacity = 16)
    val peerEvents: SharedFlow<PeerEvent> = _peerEvents.asSharedFlow()

    private data class PeerSocket(
        val peerId: String,
        val peerName: String,
        val socket: BluetoothSocket,
        val writer: BufferedWriter
    )

    private val guestSockets = ConcurrentHashMap<String, PeerSocket>()
    private val nextPeerSeq = AtomicInteger(1)

    private var serverSocket: BluetoothServerSocket? = null
    private var hostAcceptJob: Job? = null

    private var guestClientSocket: BluetoothSocket? = null
    private var guestClientWriter: BufferedWriter? = null
    private var guestReadJob: Job? = null

    @SuppressLint("MissingPermission")
    fun getLocalDeviceName(): String {
        if (!BluetoothPermissionHelper.hasAllPermissions(context)) return "Pixel"
        return bluetoothAdapter?.name?.takeIf { it.isNotBlank() } ?: "Pixel"
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<PairedDevice> {
        if (!BluetoothPermissionHelper.hasAllPermissions(context)) return emptyList()
        val adapter = bluetoothAdapter ?: return emptyList()
        return adapter.bondedDevices
            ?.map { device ->
                PairedDevice(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "Unknown Device",
                    address = device.address
                )
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    @SuppressLint("MissingPermission")
    fun startHosting() {
        if (!BluetoothPermissionHelper.hasAllPermissions(context)) {
            _connectionState.value = BtConnectionState.Error("Bluetooth permissions are required.")
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _connectionState.value = BtConnectionState.Error("Bluetooth is not supported on this device.")
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = BtConnectionState.Error("Please enable Bluetooth first.")
            return
        }

        disconnectAll()
        val localName = getLocalDeviceName()
        _connectionState.value = BtConnectionState.Hosting(localName = localName, connectedPhones = 1)

        hostAcceptJob = scope.launch {
            try {
                val srv = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, APP_UUID)
                serverSocket = srv
                while (isActive) {
                    val socket = srv.accept() ?: continue
                    if (guestSockets.size >= MAX_GUESTS) {
                        try {
                            socket.close()
                        } catch (_: IOException) {
                        }
                        continue
                    }
                    val peerId = "guest_${nextPeerSeq.getAndIncrement()}"
                    val peerName = socket.remoteDevice?.name?.takeIf { it.isNotBlank() } ?: "Guest"
                    val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
                    val peer = PeerSocket(peerId, peerName, socket, writer)
                    guestSockets[peerId] = peer
                    updateHostConnectedCount(localName)
                    _peerEvents.emit(PeerEvent.Connected(peerId, peerName))
                    launchPeerReadLoop(peer, localName)
                }
            } catch (_: IOException) {
                if (isActive && _connectionState.value is BtConnectionState.Hosting) {
                    _connectionState.value = BtConnectionState.Error("Bluetooth server stopped.")
                }
            }
        }
    }

    private fun launchPeerReadLoop(peer: PeerSocket, localName: String) {
        scope.launch {
            val reader = BufferedReader(InputStreamReader(peer.socket.inputStream, Charsets.UTF_8))
            try {
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val msg = BluetoothProtocol.decode(line)
                    if (msg != null) {
                        _incomingPackets.emit(IncomingPacket(peer.peerId, msg))
                    }
                }
            } catch (_: IOException) {
            } finally {
                guestSockets.remove(peer.peerId)
                try {
                    peer.socket.close()
                } catch (_: IOException) {
                }
                if (_connectionState.value is BtConnectionState.Hosting) {
                    updateHostConnectedCount(localName)
                    _peerEvents.emit(PeerEvent.Disconnected(peer.peerId, peer.peerName))
                }
            }
        }
    }

    private fun updateHostConnectedCount(localName: String) {
        _connectionState.value = BtConnectionState.Hosting(
            localName = localName,
            connectedPhones = 1 + guestSockets.size
        )
    }

    @SuppressLint("MissingPermission")
    fun connectToHost(device: PairedDevice) {
        if (!BluetoothPermissionHelper.hasAllPermissions(context)) {
            _connectionState.value = BtConnectionState.Error("Bluetooth permissions are required.")
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _connectionState.value = BtConnectionState.Error("Bluetooth is not supported on this device.")
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = BtConnectionState.Error("Please enable Bluetooth first.")
            return
        }

        disconnectAll()
        _connectionState.value = BtConnectionState.Connecting(device.name)

        guestReadJob = scope.launch {
            try {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                }
                val remote = adapter.getRemoteDevice(device.address)
                val socket = remote.createRfcommSocketToServiceRecord(APP_UUID)
                socket.connect()

                guestClientSocket = socket
                val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
                guestClientWriter = writer

                val localName = getLocalDeviceName()
                _connectionState.value = BtConnectionState.ConnectedAsGuest(
                    hostName = device.name,
                    localName = localName
                )

                sendLineToWriter(writer, BluetoothProtocol.encode(MjMessage.Hello(localName)))

                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val msg = BluetoothProtocol.decode(line)
                    if (msg != null) {
                        _incomingPackets.emit(IncomingPacket(HOST_PEER_ID, msg))
                    }
                }
                if (_connectionState.value is BtConnectionState.ConnectedAsGuest) {
                    _connectionState.value = BtConnectionState.Disconnected("Host disconnected.")
                }
            } catch (_: IOException) {
                if (isActive) {
                    _connectionState.value = BtConnectionState.Error(
                        "Could not connect to ${device.name}. Make sure Host tapped \"Host Table\" first."
                    )
                }
            } finally {
                closeGuestClient()
            }
        }
    }

    fun sendToPeer(peerId: String, message: MjMessage) {
        val peer = guestSockets[peerId] ?: return
        val line = BluetoothProtocol.encode(message)
        scope.launch {
            try {
                sendLineToWriter(peer.writer, line)
            } catch (_: IOException) {
            }
        }
    }

    fun broadcastFromHost(message: MjMessage) {
        val line = BluetoothProtocol.encode(message)
        val snapshot = guestSockets.values.toList()
        scope.launch {
            for (peer in snapshot) {
                try {
                    sendLineToWriter(peer.writer, line)
                } catch (_: IOException) {
                }
            }
        }
    }

    fun sendToHost(message: MjMessage) {
        val writer = guestClientWriter ?: return
        val line = BluetoothProtocol.encode(message)
        scope.launch {
            try {
                sendLineToWriter(writer, line)
            } catch (_: IOException) {
                if (_connectionState.value is BtConnectionState.ConnectedAsGuest) {
                    _connectionState.value = BtConnectionState.Disconnected("Connection to Host lost.")
                }
                closeGuestClient()
            }
        }
    }

    private fun sendLineToWriter(writer: BufferedWriter, line: String) {
        synchronized(writer) {
            writer.write(line)
            writer.newLine()
            writer.flush()
        }
    }

    fun disconnectAll() {
        hostAcceptJob?.cancel()
        hostAcceptJob = null
        guestReadJob?.cancel()
        guestReadJob = null

        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null

        for (peer in guestSockets.values) {
            try {
                peer.writer.close()
            } catch (_: IOException) {
            }
            try {
                peer.socket.close()
            } catch (_: IOException) {
            }
        }
        guestSockets.clear()

        closeGuestClient()
        _connectionState.value = BtConnectionState.Idle
    }

    private fun closeGuestClient() {
        try {
            guestClientWriter?.close()
        } catch (_: IOException) {
        }
        guestClientWriter = null

        try {
            guestClientSocket?.close()
        } catch (_: IOException) {
        }
        guestClientSocket = null
    }
}
