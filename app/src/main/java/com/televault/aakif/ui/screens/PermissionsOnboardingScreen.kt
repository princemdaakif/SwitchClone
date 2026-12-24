package com.televault.aakif.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.televault.aakif.permissions.PermissionCategory
import com.televault.aakif.permissions.PermissionGroupId
import com.televault.aakif.permissions.PermissionItemUi
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.SectionHeading
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactileHeaderBar
import com.televault.aakif.ui.components.TactileStampPill
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import kotlin.math.roundToInt

@Composable
fun PermissionsOnboardingScreen(
    permissions: List<PermissionItemUi>,
    onRefreshPermissions: () -> Unit,
    onContinueToHome: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalAppDesignTokens.current
    var walkedSpecialPermissions by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launchNextPendingSpecialPermission: () -> Unit = {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionManager.isAllFilesAccessGranted(context) ->
                runCatching { context.startActivity(PermissionManager.buildAllFilesAccessIntent(context)) }
            !PermissionManager.isWriteSettingsGranted(context) ->
                runCatching { context.startActivity(PermissionManager.buildWriteSettingsIntent(context)) }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !PermissionManager.isInstallUnknownAppsGranted(context) ->
                runCatching { context.startActivity(PermissionManager.buildInstallUnknownAppsIntent(context)) }
            !PermissionManager.isBatteryOptimizationIgnored(context) ->
                runCatching { context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context)) }
        }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
        if (!walkedSpecialPermissions) {
            walkedSpecialPermissions = true
            launchNextPendingSpecialPermission()
        }
    }

    val handleSinglePermissionRequest: (PermissionItemUi) -> Unit = { item ->
        when (item.id) {
            PermissionGroupId.ALL_FILES_ACCESS ->
                runCatching { context.startActivity(PermissionManager.buildAllFilesAccessIntent(context)) }
            PermissionGroupId.WRITE_SYSTEM_SETTINGS ->
                runCatching { context.startActivity(PermissionManager.buildWriteSettingsIntent(context)) }
            PermissionGroupId.INSTALL_PACKAGES ->
                runCatching { context.startActivity(PermissionManager.buildInstallUnknownAppsIntent(context)) }
            PermissionGroupId.BATTERY_OPTIMIZATION ->
                runCatching { context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context)) }
            else -> multiPermissionLauncher.launch(PermissionManager.runtimePermissionsForDevice().toTypedArray())
        }
    }

    val grantedCount = permissions.count { it.isGranted }
    val totalCount = permissions.size.coerceAtLeast(1)
    val coreItems = remember(permissions) { permissions.filter { it.isRequiredForCore } }
    val optionalItems = remember(permissions) { permissions.filterNot { it.isRequiredForCore } }
    val coreGrantedCount = coreItems.count { it.isGranted }
    val allCoreGranted = coreItems.all { it.isGranted }
    val allPermissionsGranted = permissions.isNotEmpty() && grantedCount == permissions.size

    val rawProgress = grantedCount.toFloat() / totalCount.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceIn(0f, 1f),
        animationSpec = if (tokens.animationsEnabled) spring(stiffness = 380f, dampingRatio = 0.82f) else tween(0),
        label = "permissionProgress"
    )
    val progressPercent = (rawProgress * 100f).roundToInt().coerceIn(0, 100)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = tokens.horizontalPadding, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (allPermissionsGranted) {
                                    onRefreshPermissions()
                                } else {
                                    walkedSpecialPermissions = false
                                    val runtimeGranted = PermissionManager.isMediaStorageGranted(context) &&
                                        PermissionManager.isBackupCommDataGranted(context) &&
                                        PermissionManager.isNotificationsGranted(context)
                                    if (runtimeGranted) {
                                        launchNextPendingSpecialPermission()
                                    } else {
                                        multiPermissionLauncher.launch(PermissionManager.runtimePermissionsForDevice().toTypedArray())
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (allPermissionsGranted) MintSuccess else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("allow_all_permissions_button")
                        ) {
                            Icon(
                                imageVector = if (allPermissionsGranted) Icons.Rounded.DoneAll else Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Allow All Permissions",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onRefreshPermissions,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("recheck_continue_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Recheck Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Button(
                                onClick = {
                                    onRefreshPermissions()
                                    onContinueToHome()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (allCoreGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = if (allCoreGranted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("skip_setup_button")
                            ) {
                                Text("Continue", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .statusBarsPadding()
            ) {
                TactileHeaderBar(
                    title = "TeleVault Quick Setup",
                    subtitle = "$grantedCount of $totalCount permissions active • Cloud Backup ready",
                    leadingIcon = Icons.Rounded.Refresh,
                    onLeadingClick = onRefreshPermissions,
                    brandIcon = Icons.Rounded.Security
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        val statusColor by animateColorAsState(
                            targetValue = when {
                                allPermissionsGranted -> MintSuccess
                                allCoreGranted -> MaterialTheme.colorScheme.primary
                                else -> AmberBadge
                            },
                            label = "statusTone"
                        )
                        TactileCard(
                            cornerRadius = tokens.cardCorner,
                            borderColor = statusColor.copy(alpha = 0.32f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        if (allCoreGranted) listOf(MintSuccess, Color(0xFF059669))
                                                        else listOf(tokens.accentStart, tokens.accentEnd)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (allCoreGranted) Icons.Rounded.VerifiedUser else Icons.Rounded.Security,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = when {
                                                    allPermissionsGranted -> "All Permissions Configured"
                                                    allCoreGranted -> "Core Cloud Backup Ready"
                                                    else -> "Set Up Backup Access"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "$grantedCount of $totalCount granted • Core $coreGrantedCount/${coreItems.size}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TactileStampPill(
                                        text = "$progressPercent%",
                                        backgroundColor = statusColor.copy(alpha = 0.14f),
                                        contentColor = statusColor
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(9.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = if (allCoreGranted) MintSuccess else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round
                                )

                                Text(
                                    text = "Grant access below so TeleVault can encrypt and back up your media, contacts, apps, and system settings to your personal Telegram Saved Messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (coreItems.isNotEmpty()) {
                        item {
                            SectionHeading(
                                title = "Essential Backup & Restore",
                                trailingText = "$coreGrantedCount/${coreItems.size} Granted"
                            )
                        }
                        items(coreItems, key = { it.id.name }) { item ->
                            CloudPermissionCard(item = item, onClick = { handleSinglePermissionRequest(item) })
                        }
                    }

                    if (optionalItems.isNotEmpty()) {
                        val optGranted = optionalItems.count { it.isGranted }
                        item {
                            SectionHeading(
                                title = "System Settings, Files & Background Sync",
                                trailingText = "$optGranted/${optionalItems.size} Granted"
                            )
                        }
                        items(optionalItems, key = { it.id.name }) { item ->
                            CloudPermissionCard(item = item, onClick = { handleSinglePermissionRequest(item) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudPermissionCard(item: PermissionItemUi, onClick: () -> Unit) {
    val icon = when (item.id) {
        PermissionGroupId.STORAGE_MEDIA -> Icons.Rounded.PermMedia
        PermissionGroupId.ALL_FILES_ACCESS -> Icons.Rounded.FolderOpen
        PermissionGroupId.BACKUP_COMM_DATA -> Icons.Rounded.Contacts
        PermissionGroupId.WRITE_SYSTEM_SETTINGS -> Icons.Rounded.SettingsApplications
        PermissionGroupId.INSTALL_PACKAGES -> Icons.Rounded.Apps
        PermissionGroupId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
        PermissionGroupId.BATTERY_OPTIMIZATION -> Icons.Rounded.BatteryChargingFull
    }
    val categoryLabel = when (item.category) {
        PermissionCategory.MEDIA_FILES -> "Storage"
        PermissionCategory.BACKUP_DATA -> "Data & Apps"
        PermissionCategory.SYSTEM_CONTROL -> "System"
        PermissionCategory.BACKGROUND -> "Sync"
    }
    val tint = if (item.isGranted) MintSuccess else MaterialTheme.colorScheme.primary
    val bg = if (item.isGranted) MintSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer

    TactileCard(
        cornerRadius = 16.dp,
        borderColor = if (item.isGranted) MintSuccess.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outlineVariant,
        onClick = { if (!item.isGranted) onClick() },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission_card_${item.id.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = item.title, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = if (item.isRequiredForCore) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = if (item.isRequiredForCore) "Core" else categoryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.plainEnglishReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                color = if (item.isGranted) MintSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.border(
                    width = 1.dp,
                    color = tint.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isGranted) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = tint, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Granted", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = tint)
                    } else {
                        Text(if (item.isSpecialSystemScreen) "Settings" else "Allow", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = tint)
                        if (item.isSpecialSystemScreen) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open Settings", tint = tint, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}
