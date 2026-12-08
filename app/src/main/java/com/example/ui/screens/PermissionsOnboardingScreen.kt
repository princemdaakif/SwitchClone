package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.permissions.PermissionCategory
import com.example.permissions.PermissionGroupId
import com.example.permissions.PermissionItemUi
import com.example.permissions.PermissionManager
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileHeaderBar
import com.example.ui.components.TactilePillChip
import com.example.ui.components.TactileStatusTag
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.MintSuccess

@Composable
fun PermissionsOnboardingScreen(
    permissions: List<PermissionItemUi>,
    onRefreshPermissions: () -> Unit,
    onContinueToHome: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var walkedSpecialPermissions by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf(PermissionCategory.MEDIA_FILES) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
        if (!walkedSpecialPermissions) {
            walkedSpecialPermissions = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionManager.isAllFilesAccessGranted(context)) {
                runCatching { context.startActivity(PermissionManager.buildAllFilesAccessIntent(context)) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !PermissionManager.isInstallUnknownAppsGranted(context)) {
                runCatching { context.startActivity(PermissionManager.buildInstallUnknownAppsIntent(context)) }
            } else if (!PermissionManager.isBatteryOptimizationIgnored(context)) {
                runCatching { context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context)) }
            }
        }
    }

    val grantedCount = permissions.count { it.isGranted }
    val totalCount = permissions.size.coerceAtLeast(1)
    val allCoreGranted = permissions.filter { it.isRequiredForCore }.all { it.isGranted }
    val visibleItems = remember(permissions, selectedCategory) {
        permissions.filter { it.category == selectedCategory }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TactileHeaderBar(
                title = "Quick Setup",
                subtitle = "$grantedCount of $totalCount permissions ready",
                leadingIcon = Icons.Rounded.Refresh,
                onLeadingClick = onRefreshPermissions,
                brandIcon = Icons.Rounded.Security
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Clean Progress Overview Card
                item {
                    TactileCard(cornerRadius = 18.dp) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "One-time setup for offline transfer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Allow access below so SwitchClone can pair over Wi-Fi Direct, scan QR codes, and keep running when your screen is locked.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { grantedCount.toFloat() / totalCount.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = if (allCoreGranted) MintSuccess else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }

                // Category Selector Pills
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PermissionCategory.entries) { category ->
                            val catItems = permissions.filter { it.category == category }
                            val catAllOk = catItems.isNotEmpty() && catItems.all { it.isGranted }
                            TactilePillChip(
                                text = "${category.title} (${catItems.count { it.isGranted }}/${catItems.size})",
                                selected = selectedCategory == category,
                                leadingIcon = if (catAllOk) Icons.Rounded.Check else null,
                                onClick = { selectedCategory = category },
                                modifier = Modifier.testTag("perm_cat_${category.name.lowercase()}")
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = selectedCategory.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                items(visibleItems, key = { it.id.name }) { item ->
                    SimplePermissionRow(
                        item = item,
                        onFixSingle = {
                            when (item.id) {
                                PermissionGroupId.ALL_FILES_ACCESS -> {
                                    runCatching {
                                        context.startActivity(PermissionManager.buildAllFilesAccessIntent(context))
                                    }
                                }
                                PermissionGroupId.INSTALL_PACKAGES -> {
                                    runCatching {
                                        context.startActivity(PermissionManager.buildInstallUnknownAppsIntent(context))
                                    }
                                }
                                PermissionGroupId.BATTERY_OPTIMIZATION -> {
                                    runCatching {
                                        context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context))
                                    }
                                }
                                else -> {
                                    multiPermissionLauncher.launch(
                                        PermissionManager.runtimePermissionsForDevice().toTypedArray()
                                    )
                                }
                            }
                        }
                    )
                }
            }

            // Simple Bottom Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            walkedSpecialPermissions = false
                            multiPermissionLauncher.launch(
                                PermissionManager.runtimePermissionsForDevice().toTypedArray()
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("allow_all_permissions_button")
                    ) {
                        Text("Allow All Permissions", fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRefreshPermissions()
                                if (allCoreGranted || grantedCount > 0) {
                                    onContinueToHome()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("recheck_continue_button")
                        ) {
                            Text(if (allCoreGranted) "Recheck & Continue" else "Recheck Status")
                        }
                        if (!allCoreGranted) {
                            TextButton(
                                onClick = onContinueToHome,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("skip_setup_button")
                            ) {
                                Text("Continue")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimplePermissionRow(
    item: PermissionItemUi,
    onFixSingle: () -> Unit
) {
    val icon = when (item.id) {
        PermissionGroupId.STORAGE_MEDIA -> Icons.Rounded.PermMedia
        PermissionGroupId.ALL_FILES_ACCESS -> Icons.Rounded.FolderOpen
        PermissionGroupId.NEARBY_WIFI_LOCATION -> Icons.Rounded.WifiFind
        PermissionGroupId.CAMERA -> Icons.Rounded.CameraAlt
        PermissionGroupId.PHONE_CLONE_DATA -> Icons.Rounded.Contacts
        PermissionGroupId.INSTALL_PACKAGES -> Icons.Rounded.Apps
        PermissionGroupId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
        PermissionGroupId.BATTERY_OPTIMIZATION -> Icons.Rounded.BatteryChargingFull
    }

    TactileCard(
        cornerRadius = 16.dp,
        onClick = { if (!item.isGranted) onFixSingle() },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission_card_${item.id.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (item.isGranted) MintSuccess else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TactileStatusTag(isGranted = item.isGranted)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.plainEnglishReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
