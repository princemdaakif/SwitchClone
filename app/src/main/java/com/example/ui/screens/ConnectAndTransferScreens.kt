package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PairingPayload
import com.example.data.model.PeerDevice
import com.example.data.model.TransferQueueItem
import com.example.data.model.TransferSessionStats
import com.example.data.model.TransferStatus
import com.example.transfer.TcpTransferEngine
import com.example.ui.components.AnimatedRadarScanner
import com.example.ui.components.QrPairingCard
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.TactileActionButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileHeaderBar
import com.example.ui.components.TactilePillChip
import com.example.ui.components.TactileStampPill
import com.example.ui.components.TransferQueueItemRow
import com.example.ui.components.TransferSessionBanner
import com.example.util.Formatters

@Composable
fun RadarConnectScreen(
    selectedCount: Int,
    wifiStatus: String,
    peers: List<PeerDevice>,
    onBack: () -> Unit,
    onRefreshRadar: () -> Unit,
    onSelectPeer: (PeerDevice) -> Unit,
    onQrPayloadScanned: (PairingPayload) -> Unit
) {
    var showQrScanner by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf("192.168.49.1") }

    LaunchedEffect(Unit) {
        onRefreshRadar()
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { payload ->
                showQrScanner = false
                onQrPayloadScanned(payload)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TactileHeaderBar(
                title = "Find Receiver",
                subtitle = "$selectedCount item(s) ready to send",
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onLeadingClick = onBack,
                trailingIcon = Icons.Rounded.Refresh,
                onTrailingClick = onRefreshRadar
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    TactileCard(cornerRadius = 20.dp) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TactileStampPill(text = wifiStatus)
                            AnimatedRadarScanner(
                                peers = peers,
                                onPeerClick = onSelectPeer
                            )
                            TactileActionButton(
                                text = "Scan Receiver QR Code",
                                icon = Icons.Rounded.QrCodeScanner,
                                onClick = { showQrScanner = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("radar_scan_qr_button")
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = if (peers.isEmpty()) "Nearby Devices" else "Discovered Devices (${peers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }

                if (peers.isEmpty()) {
                    item {
                        TactileCard(cornerRadius = 16.dp) {
                            Text(
                                text = "Looking for nearby receivers. Tap refresh or scan the receiver's QR code for instant pairing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(peers, key = { it.id }) { peer ->
                        TactileCard(
                            onClick = { onSelectPeer(peer) },
                            cornerRadius = 16.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        peer.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${peer.distanceHint} • ${peer.address}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TactilePillChip(
                                    text = "Send",
                                    selected = true,
                                    onClick = { onSelectPeer(peer) }
                                )
                            }
                        }
                    }
                }

                item {
                    TactileCard(cornerRadius = 16.dp) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Connect via IP Address",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = manualIp,
                                    onValueChange = { manualIp = it },
                                    label = { Text("Receiver IP") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                TactileActionButton(
                                    text = "Connect",
                                    onClick = {
                                        onQrPayloadScanned(
                                            PairingPayload(
                                                deviceName = "Direct Receiver",
                                                hostIp = manualIp.trim(),
                                                port = TcpTransferEngine.DEFAULT_PORT,
                                                mode = "LAN"
                                            )
                                        )
                                    },
                                    modifier = Modifier.width(114.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReceiveScreen(
    pairingPayload: PairingPayload?,
    wifiStatus: String,
    sessionStats: TransferSessionStats,
    queue: List<TransferQueueItem>,
    onBack: () -> Unit,
    onInstallApk: (String) -> Unit,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit
) {
    var expandedCat by remember { mutableStateOf<String?>(null) }
    val grouped = remember(queue) { queue.groupBy { it.categoryLabel } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TactileHeaderBar(
                title = "Receive Files",
                subtitle = "Runs reliably even when screen locks",
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onLeadingClick = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    QrPairingCard(
                        payload = pairingPayload,
                        statusText = wifiStatus
                    )
                }

                if (sessionStats.isActive || queue.isNotEmpty()) {
                    item {
                        TransferSessionBanner(
                            stats = sessionStats,
                            onTogglePause = onTogglePause,
                            onCancel = onCancel
                        )
                    }
                }

                if (grouped.isNotEmpty()) {
                    item {
                        Text(
                            text = "Incoming by Category (${grouped.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(grouped.keys.toList(), key = { it }) { catName ->
                        val itemsInCat = grouped[catName].orEmpty()
                        val expanded = expandedCat == catName
                        val done = itemsInCat.count { it.status == TransferStatus.COMPLETED }
                        val total = itemsInCat.sumOf { it.totalBytes }
                        TactileCard(
                            onClick = { expandedCat = if (expanded) null else catName },
                            cornerRadius = 16.dp
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            catName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "$done / ${itemsInCat.size} files • ${Formatters.formatBytes(total)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Expand category"
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(
                                        modifier = Modifier.padding(top = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsInCat.forEach { item ->
                                            TransferQueueItemRow(item = item, onInstallApk = onInstallApk)
                                        }
                                    }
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
fun LiveTransferQueueScreen(
    stats: TransferSessionStats,
    queue: List<TransferQueueItem>,
    onBack: () -> Unit,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onInstallApk: (String) -> Unit
) {
    var activeCategory by remember { mutableStateOf<String?>(null) }
    val categories = remember(queue) { queue.map { it.categoryLabel }.distinct() }
    val visibleItems = remember(queue, activeCategory) {
        if (activeCategory == null) queue else queue.filter { it.categoryLabel == activeCategory }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TactileHeaderBar(
                title = "Live Transfer",
                subtitle = stats.connectedPeerName.ifBlank { "Active background session" },
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onLeadingClick = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    TransferSessionBanner(
                        stats = stats,
                        onTogglePause = onTogglePause,
                        onCancel = onCancel
                    )
                }
                if (categories.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                TactilePillChip(
                                    text = "All (${queue.size})",
                                    selected = activeCategory == null,
                                    onClick = { activeCategory = null }
                                )
                            }
                            items(categories) { cat ->
                                TactilePillChip(
                                    text = cat,
                                    selected = activeCategory == cat,
                                    onClick = { activeCategory = cat }
                                )
                            }
                        }
                    }
                }
                items(visibleItems, key = { it.id }) { item ->
                    TransferQueueItemRow(item = item, onInstallApk = onInstallApk)
                }
                if (!stats.isActive) {
                    item {
                        TactileActionButton(
                            text = "Done",
                            isPrimary = false,
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
