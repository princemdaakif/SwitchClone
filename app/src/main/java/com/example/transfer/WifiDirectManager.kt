package com.example.transfer

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.NetworkInfo
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.data.model.PairingPayload
import com.example.data.model.PeerDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.random.Random

class WifiDirectManager(private val context: Context) {

    private val p2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var receiverRegistered = false

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _connectionState = MutableStateFlow("Idle")
    val connectionState: StateFlow<String> = _connectionState.asStateFlow()

    private val _connectedHostIp = MutableStateFlow<String?>(null)
    val connectedHostIp: StateFlow<String?> = _connectedHostIp.asStateFlow()

    private val _isGroupOwner = MutableStateFlow(false)
    val isGroupOwner: StateFlow<Boolean> = _isGroupOwner.asStateFlow()

    private val _pairingPayload = MutableStateFlow<PairingPayload?>(null)
    val pairingPayload: StateFlow<PairingPayload?> = _pairingPayload.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    p2pManager?.requestPeers(channel) { peerList ->
                        val mapped = peerList.deviceList.mapIndexed { idx, device ->
                            PeerDevice(
                                id = device.deviceAddress ?: "peer_$idx",
                                name = device.deviceName.ifBlank { "Android Phone" },
                                address = device.deviceAddress ?: "",
                                port = TcpTransferEngine.DEFAULT_PORT,
                                signalStrength = 85 - (idx * 7).coerceAtMost(40),
                                distanceHint = "Wi-Fi Direct"
                            )
                        }
                        _discoveredPeers.value = mapped
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    @Suppress("DEPRECATION")
                    val networkInfo = intent.getParcelableExtra<NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)
                    if (networkInfo?.isConnected == true) {
                        p2pManager?.requestConnectionInfo(channel) { info: WifiP2pInfo? ->
                            if (info != null && info.groupFormed) {
                                _isGroupOwner.value = info.isGroupOwner
                                val host = info.groupOwnerAddress?.hostAddress
                                _connectedHostIp.value = host
                                _connectionState.value = if (info.isGroupOwner) {
                                    "Receiver Ready (Group Owner)"
                                } else {
                                    "Connected to $host"
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun initialize() {
        if (channel == null && p2pManager != null) {
            channel = p2pManager.initialize(context, Looper.getMainLooper(), null)
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
            receiverRegistered = true
        }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery(onError: (String) -> Unit = {}) {
        initialize()
        val mgr = p2pManager
        val ch = channel
        if (mgr == null || ch == null) {
            _connectionState.value = "Wi-Fi Direct unavailable on this device"
            onError("Wi-Fi Direct hardware is not available.")
            return
        }
        _connectionState.value = "Scanning for nearby phones..."
        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _connectionState.value = "Radar active • Looking for receivers"
            }

            override fun onFailure(reason: Int) {
                _connectionState.value = "Radar ready (LAN / QR fallback active)"
                onError("Wi-Fi Direct scan status code: $reason")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun startReceiverHost(deviceName: String, port: Int = TcpTransferEngine.DEFAULT_PORT) {
        initialize()
        val pin = Random.nextInt(1000, 9999).toString()
        val localIp = findBestLocalIpv4Address()

        _pairingPayload.value = PairingPayload(
            deviceName = deviceName,
            hostIp = localIp,
            port = port,
            sessionPin = pin,
            mode = "WIFI_DIRECT"
        )
        _connectionState.value = "Creating Wi-Fi Direct group..."

        val mgr = p2pManager
        val ch = channel
        if (mgr != null && ch != null) {
            mgr.createGroup(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    val refreshedIp = findBestLocalIpv4Address()
                    _isGroupOwner.value = true
                    _connectedHostIp.value = refreshedIp
                    _pairingPayload.value = PairingPayload(
                        deviceName = deviceName,
                        hostIp = refreshedIp,
                        port = port,
                        sessionPin = pin,
                        mode = "WIFI_DIRECT"
                    )
                    _connectionState.value = "Ready to receive • Scan QR or connect"
                }

                override fun onFailure(reason: Int) {
                    // Fallback to Local-Only Hotspot on Android 8+
                    startLocalOnlyHotspot(deviceName, port, pin)
                }
            })
        } else {
            startLocalOnlyHotspot(deviceName, port, pin)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocalOnlyHotspot(deviceName: String, port: Int, pin: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _connectionState.value = "Ready on local Wi-Fi (${findBestLocalIpv4Address()})"
            return
        }
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager == null) {
            _connectionState.value = "Listening on ${findBestLocalIpv4Address()}:$port"
            return
        }
        runCatching {
            wifiManager.startLocalOnlyHotspot(
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                        hotspotReservation = reservation
                        val config = reservation.wifiConfiguration
                        val ssid = config?.SSID ?: "SwitchClone_AP"
                        @Suppress("DEPRECATION")
                        val pass = config?.preSharedKey ?: ""
                        val ip = findBestLocalIpv4Address()
                        _pairingPayload.value = PairingPayload(
                            deviceName = deviceName,
                            hostIp = ip,
                            port = port,
                            ssid = ssid,
                            passphrase = pass,
                            sessionPin = pin,
                            mode = "HOTSPOT"
                        )
                        _connectionState.value = "Hotspot Active: $ssid"
                    }

                    override fun onFailed(reason: Int) {
                        val ip = findBestLocalIpv4Address()
                        _pairingPayload.value = PairingPayload(
                            deviceName = deviceName,
                            hostIp = ip,
                            port = port,
                            sessionPin = pin,
                            mode = "LAN"
                        )
                        _connectionState.value = "Listening on LAN ($ip:$port)"
                    }
                },
                Handler(Looper.getMainLooper())
            )
        }.onFailure {
            _connectionState.value = "Listening on LAN (${findBestLocalIpv4Address()}:$port)"
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(peer: PeerDevice, onConnected: (String) -> Unit, onError: (String) -> Unit) {
        if (!peer.isWifiDirect && peer.address.contains('.')) {
            _connectedHostIp.value = peer.address
            _connectionState.value = "Connected to ${peer.name}"
            onConnected(peer.address)
            return
        }
        val mgr = p2pManager
        val ch = channel
        if (mgr == null || ch == null) {
            onError("Wi-Fi Direct unavailable")
            return
        }
        val config = WifiP2pConfig().apply {
            deviceAddress = peer.address
        }
        _connectionState.value = "Pairing with ${peer.name}..."
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _connectionState.value = "Negotiating P2P link..."
                // Group owner IP is typically 192.168.49.1 for Android Wi-Fi Direct
                val ip = _connectedHostIp.value ?: "192.168.49.1"
                onConnected(ip)
            }

            override fun onFailure(reason: Int) {
                onError("Could not pair with ${peer.name} (code $reason)")
            }
        })
    }

    fun stopAll() {
        runCatching {
            hotspotReservation?.close()
            hotspotReservation = null
        }
        runCatching {
            channel?.let { ch ->
                p2pManager?.stopPeerDiscovery(ch, null)
                p2pManager?.removeGroup(ch, null)
            }
        }
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        _connectionState.value = "Idle"
    }

    fun findBestLocalIpv4Address(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = interfaces
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }

            candidates.firstOrNull { it.startsWith("192.168.49.") }
                ?: candidates.firstOrNull { it.startsWith("192.168.") }
                ?: candidates.firstOrNull { it.startsWith("10.") }
                ?: candidates.firstOrNull()
                ?: "192.168.49.1"
        }.getOrDefault("192.168.49.1")
    }
}
