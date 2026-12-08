package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryTransferState
import com.example.data.model.CloneCategorySummary
import com.example.data.model.CloneCategoryType
import com.example.data.model.CloneRole
import com.example.data.model.PairingPayload
import com.example.data.model.PeerDevice
import com.example.data.model.TransferQueueItem
import com.example.data.model.TransferSessionStats
import com.example.data.model.TransferStatus
import com.example.transfer.TcpTransferEngine
import com.example.ui.CloneWizardStep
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
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandSky
import com.example.ui.theme.MintSuccess
import com.example.util.Formatters

private enum class CloneDataGroup(val label: String) {
    PERSONAL("Personal"),
    MEDIA("Media & Docs"),
    APPS("Apps & Data")
}

@Composable
fun PhoneCloneScreen(
    step: CloneWizardStep,
    role: CloneRole?,
    pairingPayload: PairingPayload?,
    wifiStatus: String,
    discoveredPeers: List<PeerDevice>,
    categories: List<CloneCategorySummary>,
    isScanningData: Boolean,
    shizukuModeEnabled: Boolean,
    sessionStats: TransferSessionStats,
    queue: List<TransferQueueItem>,
    onBackToHome: () -> Unit,
    onSelectRole: (CloneRole) -> Unit,
    onStepBack: () -> Unit,
    onResetWizard: () -> Unit,
    onRefreshRadar: () -> Unit,
    onPairPeer: (PeerDevice) -> Unit,
    onPairQr: (PairingPayload) -> Unit,
    onToggleCategory: (CloneCategoryType) -> Unit,
    onToggleShizuku: (Boolean) -> Unit,
    onStartCloning: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onInstallApk: (String) -> Unit
) {
    if (step != CloneWizardStep.ROLE_SELECTION) {
        BackHandler { onStepBack() }
    }

    val subtitle = when (step) {
        CloneWizardStep.ROLE_SELECTION -> "Step 1 of 3 • Select old or new phone"
        CloneWizardStep.PAIRING -> "Step 2 of 3 • Connect phones"
        CloneWizardStep.DATA_SELECTION -> "Step 3 of 3 • Select categories"
        CloneWizardStep.CLONING_DASHBOARD -> "Cloning • Runs when screen locks"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TactileHeaderBar(
            title = "Phone Clone",
            subtitle = subtitle,
            leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
            onLeadingClick = {
                if (step != CloneWizardStep.ROLE_SELECTION) onStepBack() else onBackToHome()
            },
            trailingIcon = if (step == CloneWizardStep.PAIRING && role == CloneRole.OLD_PHONE_SENDER) Icons.Rounded.Refresh else null,
            onTrailingClick = if (step == CloneWizardStep.PAIRING && role == CloneRole.OLD_PHONE_SENDER) onRefreshRadar else null
        )

        when (step) {
            CloneWizardStep.ROLE_SELECTION -> RoleSelectionStep(onSelectRole = onSelectRole)
            CloneWizardStep.PAIRING -> {
                if (role == CloneRole.NEW_PHONE_RECEIVER) {
                    NewPhoneReceiverPairingStep(
                        pairingPayload = pairingPayload,
                        wifiStatus = wifiStatus,
                        sessionStats = sessionStats,
                        queue = queue,
                        onTogglePause = onTogglePause,
                        onCancel = onCancelTransfer,
                        onInstallApk = onInstallApk
                    )
                } else {
                    OldPhoneSenderPairingStep(
                        wifiStatus = wifiStatus,
                        peers = discoveredPeers,
                        onRefreshRadar = onRefreshRadar,
                        onPairPeer = onPairPeer,
                        onPairQr = onPairQr
                    )
                }
            }
            CloneWizardStep.DATA_SELECTION -> {
                DataSelectionStep(
                    categories = categories,
                    isScanning = isScanningData,
                    shizukuModeEnabled = shizukuModeEnabled,
                    onToggleCategory = onToggleCategory,
                    onToggleShizuku = onToggleShizuku,
                    onStartCloning = onStartCloning
                )
            }
            CloneWizardStep.CLONING_DASHBOARD -> {
                LiveCloneDashboardStep(
                    categories = categories.filter { it.isSelected },
                    stats = sessionStats,
                    queue = queue,
                    onTogglePause = onTogglePause,
                    onCancel = onCancelTransfer,
                    onFinish = onResetWizard
                )
            }
        }
    }
}

@Composable
private fun RoleSelectionStep(onSelectRole: (CloneRole) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TactileCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                borderColor = BrandBlue.copy(alpha = 0.25f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Move everything to your new phone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "No cables or mobile data required. Keeps transferring even if your screen turns off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            ShareItCloneRoleCard(
                title = "This is the Old Phone",
                subtitle = "Send contacts, SMS, call logs, apps & media",
                badge = "Sender",
                icon = Icons.Rounded.ArrowUpward,
                gradient = listOf(BrandBlue, BrandIndigo),
                onClick = { onSelectRole(CloneRole.OLD_PHONE_SENDER) },
                modifier = Modifier.testTag("clone_role_old_phone")
            )
        }

        item {
            ShareItCloneRoleCard(
                title = "This is the New Phone",
                subtitle = "Display QR code & receive all data offline",
                badge = "Receiver",
                icon = Icons.Rounded.ArrowDownward,
                gradient = listOf(BrandSky, BrandBlue),
                onClick = { onSelectRole(CloneRole.NEW_PHONE_RECEIVER) },
                modifier = Modifier.testTag("clone_role_new_phone")
            )
        }
    }
}

@Composable
private fun ShareItCloneRoleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    gradient: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TactileCard(
        onClick = onClick,
        cornerRadius = 20.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandBlue,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NewPhoneReceiverPairingStep(
    pairingPayload: PairingPayload?,
    wifiStatus: String,
    sessionStats: TransferSessionStats,
    queue: List<TransferQueueItem>,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onInstallApk: (String) -> Unit
) {
    var expandedCategory by remember { mutableStateOf<String?>(null) }
    val grouped = remember(queue) { queue.groupBy { it.categoryLabel } }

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
            items(grouped.keys.toList(), key = { it }) { catName ->
                val itemsInCat = grouped[catName].orEmpty()
                val isExpanded = expandedCategory == catName
                CategoryQueueAccordion(
                    categoryName = catName,
                    items = itemsInCat,
                    expanded = isExpanded,
                    onToggleExpand = { expandedCategory = if (isExpanded) null else catName },
                    onInstallApk = onInstallApk
                )
            }
        }
    }
}

@Composable
private fun OldPhoneSenderPairingStep(
    wifiStatus: String,
    peers: List<PeerDevice>,
    onRefreshRadar: () -> Unit,
    onPairPeer: (PeerDevice) -> Unit,
    onPairQr: (PairingPayload) -> Unit
) {
    var showScanner by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf("192.168.49.1") }

    if (showScanner) {
        QrScannerDialog(
            onQrScanned = {
                showScanner = false
                onPairQr(it)
            },
            onDismiss = { showScanner = false }
        )
    }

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
                    AnimatedRadarScanner(peers = peers, onPeerClick = onPairPeer)
                    TactileActionButton(
                        text = "Scan New Phone's QR Code",
                        icon = Icons.Rounded.QrCodeScanner,
                        onClick = { showScanner = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clone_scan_qr_button")
                    )
                    Spacer(Modifier.height(10.dp))
                    TactileActionButton(
                        text = "Rescan Nearby Devices",
                        icon = Icons.Rounded.Refresh,
                        isPrimary = false,
                        onClick = onRefreshRadar,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        items(peers, key = { it.id }) { peer ->
            TactileCard(onClick = { onPairPeer(peer) }, cornerRadius = 16.dp) {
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
                        Text(peer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            peer.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TactilePillChip(text = "Connect", selected = true, onClick = { onPairPeer(peer) })
                }
            }
        }

        item {
            TactileCard(cornerRadius = 16.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Connect via IP Address",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualIp,
                            onValueChange = { manualIp = it },
                            label = { Text("New Phone IP") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        TactileActionButton(
                            text = "Continue",
                            onClick = {
                                onPairQr(
                                    PairingPayload(
                                        deviceName = "New Phone",
                                        hostIp = manualIp.trim(),
                                        port = TcpTransferEngine.DEFAULT_PORT
                                    )
                                )
                            },
                            modifier = Modifier
                                .width(116.dp)
                                .testTag("clone_manual_connect_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DataSelectionStep(
    categories: List<CloneCategorySummary>,
    isScanning: Boolean,
    shizukuModeEnabled: Boolean,
    onToggleCategory: (CloneCategoryType) -> Unit,
    onToggleShizuku: (Boolean) -> Unit,
    onStartCloning: () -> Unit
) {
    var activeGroup by remember { mutableStateOf(CloneDataGroup.PERSONAL) }
    val selectedCategories = categories.filter { it.isSelected }
    val totalSelectedBytes = selectedCategories.sumOf { it.totalBytes }
    val totalSelectedItems = selectedCategories.sumOf { it.itemCount }

    val groupCategories = remember(categories, activeGroup) {
        categories.filter { cat ->
            when (activeGroup) {
                CloneDataGroup.PERSONAL -> cat.type in listOf(
                    CloneCategoryType.CONTACTS,
                    CloneCategoryType.SMS,
                    CloneCategoryType.CALL_LOGS
                )
                CloneDataGroup.MEDIA -> cat.type in listOf(
                    CloneCategoryType.PHOTOS,
                    CloneCategoryType.VIDEOS,
                    CloneCategoryType.MUSIC,
                    CloneCategoryType.DOCUMENTS
                )
                CloneDataGroup.APPS -> cat.type in listOf(
                    CloneCategoryType.APPS,
                    CloneCategoryType.APP_DATA
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isScanning) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Scanning device data...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CloneDataGroup.entries) { grp ->
                            TactilePillChip(
                                text = grp.label,
                                selected = activeGroup == grp,
                                onClick = { activeGroup = grp }
                            )
                        }
                    }
                }

                items(groupCategories, key = { it.type.name }) { category ->
                    CloneCategoryCard(
                        summary = category,
                        onToggle = { onToggleCategory(category.type) }
                    )
                }

                if (activeGroup == CloneDataGroup.APPS) {
                    item {
                        TactileCard(
                            cornerRadius = 16.dp,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Terminal,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Advanced Mode (Shizuku / ADB)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Switch(
                                        checked = shizukuModeEnabled,
                                        onCheckedChange = onToggleShizuku,
                                        modifier = Modifier.testTag("shizuku_mode_switch")
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Android limits private /data/data access for security. Standard mode transfers shared Android/data files; Advanced Mode enables Shizuku/ADB backup export.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$totalSelectedItems items • ${selectedCategories.size} categories",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = Formatters.formatBytes(totalSelectedBytes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    TactileActionButton(
                        text = "Start Phone Clone",
                        onClick = onStartCloning,
                        enabled = selectedCategories.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_phone_clone_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun CloneCategoryCard(
    summary: CloneCategorySummary,
    onToggle: () -> Unit
) {
    val icon = when (summary.type) {
        CloneCategoryType.CONTACTS -> Icons.Rounded.Contacts
        CloneCategoryType.SMS -> Icons.Rounded.Sms
        CloneCategoryType.CALL_LOGS -> Icons.Rounded.Call
        CloneCategoryType.PHOTOS -> Icons.Rounded.PhotoLibrary
        CloneCategoryType.VIDEOS -> Icons.Rounded.VideoLibrary
        CloneCategoryType.MUSIC -> Icons.Rounded.MusicNote
        CloneCategoryType.DOCUMENTS -> Icons.Rounded.Description
        CloneCategoryType.APPS -> Icons.Rounded.Apps
        CloneCategoryType.APP_DATA -> Icons.Rounded.FolderShared
    }

    TactileCard(onClick = onToggle, cornerRadius = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = summary.isSelected,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("clone_checkbox_${summary.type.name.lowercase()}")
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.type.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(summary.type.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${summary.itemCount}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(Formatters.formatBytes(summary.totalBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LiveCloneDashboardStep(
    categories: List<CloneCategorySummary>,
    stats: TransferSessionStats,
    queue: List<TransferQueueItem>,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onFinish: () -> Unit
) {
    var expandedCat by remember { mutableStateOf<CloneCategoryType?>(null) }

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

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Category Progress",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LockClock, contentDescription = null, tint = MintSuccess, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Screen-off safe",
                        style = MaterialTheme.typography.labelMedium,
                        color = MintSuccess,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        items(categories, key = { it.type.name }) { cat ->
            val isExpanded = expandedCat == cat.type
            val catQueueItems = queue.filter { it.categoryLabel.equals(cat.type.displayName, ignoreCase = true) }

            TactileCard(
                onClick = { expandedCat = if (isExpanded) null else cat.type },
                cornerRadius = 16.dp
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.type.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${cat.completedItems} / ${cat.itemCount} items • ${Formatters.formatBytes(cat.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            when (cat.transferState) {
                                CategoryTransferState.COMPLETED -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Completed", tint = MintSuccess)
                                CategoryTransferState.IN_PROGRESS -> Icon(Icons.Rounded.Sync, contentDescription = "Transferring", tint = MaterialTheme.colorScheme.primary)
                                CategoryTransferState.FAILED -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Failed", tint = MaterialTheme.colorScheme.error)
                                else -> Text("Queued", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle category details"
                            )
                        }
                    }

                    AnimatedVisibility(visible = isExpanded && catQueueItems.isNotEmpty()) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            catQueueItems.take(20).forEach { item ->
                                TransferQueueItemRow(item = item)
                            }
                        }
                    }
                }
            }
        }

        if (!stats.isActive) {
            item {
                TactileActionButton(
                    text = "Done & Return",
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CategoryQueueAccordion(
    categoryName: String,
    items: List<TransferQueueItem>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onInstallApk: (String) -> Unit
) {
    val completed = items.count { it.status == TransferStatus.COMPLETED }
    val totalBytes = items.sumOf { it.totalBytes }
    TactileCard(
        onClick = onToggleExpand,
        cornerRadius = 16.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(categoryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "$completed / ${items.size} items • ${Formatters.formatBytes(totalBytes)}",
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
                    items.forEach { item ->
                        TransferQueueItemRow(item = item, onInstallApk = onInstallApk)
                    }
                }
            }
        }
    }
}
