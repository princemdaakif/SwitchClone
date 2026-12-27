package com.televault.aakif.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.TelegramBackupWorker
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatScheduleTime(hour24: Int, minute: Int): String {
    val safeHour = hour24.coerceIn(0, 23)
    val safeMin = minute.coerceIn(0, 59)
    val display12 = if (safeHour % 12 == 0) 12 else safeHour % 12
    val amPm = if (safeHour < 12) "AM" else "PM"
    return "%d:%02d %s".format(display12, safeMin, amPm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupScheduleScreen(
    settings: AppSettings,
    onSave: (
        mode: BackupScheduleMode,
        hour: Int,
        minute: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        batteryNotLow: Boolean,
        syncPhotosSameTime: Boolean
    ) -> Unit,
    onBack: () -> Unit
) {
    var selectedMode by remember(settings.cloudScheduleMode) { mutableStateOf(settings.cloudScheduleMode) }
    var selectedHour24 by remember(settings.cloudScheduleHour) { mutableIntStateOf(settings.cloudScheduleHour) }
    var selectedMinute by remember(settings.cloudScheduleMinute) { mutableIntStateOf(settings.cloudScheduleMinute) }
    var wifiOnly by remember(settings.cloudWifiOnly) { mutableStateOf(settings.cloudWifiOnly) }
    var chargingOnly by remember(settings.cloudChargingOnly) { mutableStateOf(settings.cloudChargingOnly) }
    var batteryNotLow by remember(settings.cloudBatteryNotLow) { mutableStateOf(settings.cloudBatteryNotLow) }
    var syncPhotosSameTime by remember(settings.photoBackupSchedule) {
        mutableStateOf(settings.photoBackupSchedule != PhotoBackupSchedule.OFF)
    }

    val isEnabled = selectedMode != BackupScheduleMode.OFF
    val isPm = selectedHour24 >= 12
    val displayHour12 = if (selectedHour24 % 12 == 0) 12 else selectedHour24 % 12

    val nextRunSummary = remember(selectedMode, selectedHour24, selectedMinute) {
        if (selectedMode == BackupScheduleMode.OFF) {
            "Automatic backups are paused"
        } else {
            val delayMs = TelegramBackupWorker.computeInitialDelayMillis(selectedHour24, selectedMinute)
            val nextDate = Date(System.currentTimeMillis() + delayMs)
            val fmt = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
            "Next run around ${fmt.format(nextDate)}"
        }
    }

    val tokens = LocalAppDesignTokens.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ).let { colors ->
                TopAppBar(
                    colors = colors,
                    title = { Text("Auto-Backup Schedule", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("auto_backup_schedule_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 0.dp,
                color = MaterialTheme.colorScheme.surface,
                border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        onSave(
                            selectedMode,
                            selectedHour24,
                            selectedMinute,
                            wifiOnly,
                            chargingOnly,
                            batteryNotLow,
                            syncPhotosSameTime
                        )
                        onBack()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(52.dp)
                        .testTag("save_auto_backup_schedule_button")
                ) {
                    Text("Save Schedule", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Live next-run preview banner
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        VaultTintedIconBox(
                            icon = Icons.Rounded.Schedule,
                            tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            boxSize = 44.dp,
                            cornerRadius = 12.dp,
                            iconSize = 22.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = if (isEnabled) {
                                    "${selectedMode.label} • ${formatScheduleTime(selectedHour24, selectedMinute)}"
                                } else {
                                    "Manual Only"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = nextRunSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // One-tap Nightly Wi-Fi + Charging preset
            item {
                val isNightlyCloudActive =
                    selectedMode == BackupScheduleMode.DAILY &&
                        selectedHour24 == 2 &&
                        selectedMinute == 0 &&
                        wifiOnly &&
                        chargingOnly &&
                        batteryNotLow &&
                        syncPhotosSameTime
                Surface(
                    onClick = {
                        selectedMode = BackupScheduleMode.DAILY
                        selectedHour24 = 2
                        selectedMinute = 0
                        wifiOnly = true
                        chargingOnly = true
                        batteryNotLow = true
                        syncPhotosSameTime = true
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = when {
                        isNightlyCloudActive -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        tokens.isAmoled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        else -> null
                    },
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("schedule_nightly_preset_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        VaultTintedIconBox(icon = Icons.Rounded.Bedtime)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nightly • 2:00 AM on Wi-Fi + Charging",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Recommended hands-free preset for photos, videos & files",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isNightlyCloudActive) "Selected" else "Use",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Frequency selector
            item {
                TactileCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Frequency",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Choose how often TeleVault runs background backups via WorkManager.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BackupScheduleMode.entries) { mode ->
                                TactilePillChip(
                                    text = mode.label,
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode }
                                )
                            }
                        }
                    }
                }
            }

            // Exact Hour & Minute Picker
            item {
                TactileCard(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .alpha(if (isEnabled) 1f else 0.5f)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Preferred Time",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = isEnabled,
                                    onClick = { selectedHour24 = (selectedHour24 + 23) % 24 },
                                    modifier = Modifier.testTag("schedule_hour_minus")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Previous hour")
                                }
                                Text(
                                    text = formatScheduleTime(selectedHour24, selectedMinute),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    enabled = isEnabled,
                                    onClick = { selectedHour24 = (selectedHour24 + 1) % 24 },
                                    modifier = Modifier.testTag("schedule_hour_plus")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Next hour")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !isPm,
                                    enabled = isEnabled,
                                    onClick = {
                                        if (isPm) selectedHour24 -= 12
                                    },
                                    label = { Text("AM") },
                                    modifier = Modifier.testTag("schedule_ampm_am")
                                )
                                FilterChip(
                                    selected = isPm,
                                    enabled = isEnabled,
                                    onClick = {
                                        if (!isPm) selectedHour24 += 12
                                    },
                                    label = { Text("PM") },
                                    modifier = Modifier.testTag("schedule_ampm_pm")
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "Hour: $displayHour12 ${if (isPm) "PM" else "AM"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = displayHour12.toFloat(),
                                onValueChange = { raw ->
                                    val h12 = raw.roundToInt().coerceIn(1, 12)
                                    val base = h12 % 12
                                    selectedHour24 = if (isPm) base + 12 else base
                                },
                                valueRange = 1f..12f,
                                steps = 10,
                                enabled = isEnabled,
                                modifier = Modifier.testTag("schedule_hour_slider")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Minutes",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0, 15, 30, 45).forEach { min ->
                                    FilterChip(
                                        selected = selectedMinute == min,
                                        enabled = isEnabled,
                                        onClick = { selectedMinute = min },
                                        label = { Text(":%02d".format(min)) }
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Android WorkManager may flex execution slightly around this time to preserve battery life.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Smart Conditions
            item {
                TactileCard(modifier = Modifier.widthIn(max = 600.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Conditions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        ScheduleConditionRow(
                            icon = Icons.Rounded.Wifi,
                            title = "Wi-Fi Only",
                            subtitle = "Avoid mobile data during background backups",
                            checked = wifiOnly,
                            onCheckedChange = { wifiOnly = it }
                        )
                        ScheduleConditionRow(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "While Charging Only",
                            subtitle = "Wait until your phone is plugged in",
                            checked = chargingOnly,
                            onCheckedChange = { chargingOnly = it }
                        )
                        ScheduleConditionRow(
                            icon = Icons.Rounded.BatteryStd,
                            title = "Skip When Battery Is Low",
                            subtitle = "Pause automatic backups when battery saver kicks in",
                            checked = batteryNotLow,
                            onCheckedChange = { batteryNotLow = it }
                        )
                        ScheduleConditionRow(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = "Include Photos & Videos",
                            subtitle = "Sync your gallery at this same scheduled time",
                            checked = syncPhotosSameTime,
                            onCheckedChange = { syncPhotosSameTime = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleConditionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        VaultTintedIconBox(icon = icon)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
