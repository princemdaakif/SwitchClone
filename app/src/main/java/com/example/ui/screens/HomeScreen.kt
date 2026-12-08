package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import com.example.backup.BackupAccessMode
import com.example.data.model.FileCategoryTab
import com.example.data.model.PairingPayload
import com.example.data.model.ThemeMode
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.SectionHeading
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileStampPill
import com.example.ui.theme.AmberBadge
import com.example.ui.theme.BrandSky
import com.example.ui.theme.CoralOrange
import com.example.ui.theme.LocalAppDesignTokens
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.VioletAccent

@Composable
fun HomeScreen(
    deviceName: String,
    backupAccessMode: BackupAccessMode,
    telegramLinked: Boolean,
    telegramChatLabel: String,
    themeMode: ThemeMode,
    missingCorePermissionsCount: Int,
    onSendClick: (FileCategoryTab?) -> Unit,
    onReceiveClick: () -> Unit,
    onPhoneCloneClick: () -> Unit,
    onBackupClick: () -> Unit,
    onToggleThemeQuick: () -> Unit,
    onOpenPermissionsClick: () -> Unit,
    onQrQuickScanned: (PairingPayload) -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    var showQrScanner by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(!tokens.animationsEnabled) }

    LaunchedEffect(Unit) {
        visible = true
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { payload ->
                showQrScanner = false
                onQrQuickScanned(payload)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    val quickCategories = remember {
        listOf(
            Triple(FileCategoryTab.APPS, "Apps", MintSuccess) to Icons.Rounded.Apps,
            Triple(FileCategoryTab.PHOTOS, "Photos", Color(0xFF2563EB)) to Icons.Rounded.PhotoLibrary,
            Triple(FileCategoryTab.VIDEOS, "Videos", VioletAccent) to Icons.Rounded.VideoLibrary,
            Triple(FileCategoryTab.MUSIC, "Music", CoralOrange) to Icons.Rounded.MusicNote,
            Triple(FileCategoryTab.FILES, "Files", AmberBadge) to Icons.Rounded.Folder
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Polished SHAREit-inspired Hero Header using Theme Engine accent gradient
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                        .background(Brush.linearGradient(listOf(tokens.accentStart, tokens.accentEnd)))
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = size.width * 0.42f,
                            center = Offset(size.width * 0.90f, size.height * 0.14f)
                        )
                        drawCircle(
                            color = BrandSky.copy(alpha = 0.16f),
                            radius = size.width * 0.34f,
                            center = Offset(size.width * 0.08f, size.height * 0.92f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "SwitchClone",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "$deviceName • ${backupAccessMode.badge}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onToggleThemeQuick,
                                    modifier = Modifier.testTag("home_theme_quick_button")
                                ) {
                                    Icon(
                                        imageVector = if (themeMode == ThemeMode.DARK || themeMode == ThemeMode.AMOLED)
                                            Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = "Switch Theme",
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = { showQrScanner = true },
                                    modifier = Modifier.testTag("home_qr_scan_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = "Scan QR",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HeroCircleAction(
                                label = "Send",
                                sublabel = "Share files",
                                icon = Icons.AutoMirrored.Rounded.Send,
                                iconTint = tokens.accentStart,
                                animationsEnabled = tokens.animationsEnabled,
                                onClick = { onSendClick(null) },
                                modifier = Modifier.testTag("home_send_button")
                            )
                            HeroCircleAction(
                                label = "Receive",
                                sublabel = "Wait & get",
                                icon = Icons.Rounded.ArrowDownward,
                                iconTint = BrandSky,
                                animationsEnabled = tokens.animationsEnabled,
                                onClick = onReceiveClick,
                                modifier = Modifier.testTag("home_receive_button")
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                    }
                }
            }

            if (missingCorePermissionsCount > 0) {
                item {
                    Spacer(Modifier.height(tokens.sectionSpacing))
                    Box(modifier = Modifier.padding(horizontal = tokens.horizontalPadding)) {
                        TactileCard(
                            onClick = onOpenPermissionsClick,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$missingCorePermissionsCount permission(s) pending • Tap to allow",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Share by Category Card
            item {
                Spacer(Modifier.height(tokens.sectionSpacing + 4.dp))
                AnimatedVisibility(
                    visible = visible,
                    enter = if (tokens.animationsEnabled) fadeIn() + slideInVertically { it / 8 } else fadeIn()
                ) {
                    Box(modifier = Modifier.padding(horizontal = tokens.horizontalPadding)) {
                        TactileCard {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                                SectionHeading(title = "Share by Category", trailingText = "Fast Offline")
                                Spacer(Modifier.height(14.dp))
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val circleSize = if (maxWidth > 520.dp) 56.dp else 48.dp
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        quickCategories.forEach { (info, icon) ->
                                            val (tab, title, tint) = info
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onSendClick(tab) }
                                                    .padding(vertical = 6.dp)
                                                    .testTag("quick_send_${tab.name.lowercase()}")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(circleSize)
                                                        .clip(CircleShape)
                                                        .background(tint.copy(alpha = 0.14f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = icon,
                                                        contentDescription = title,
                                                        tint = tint,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1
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

            // Complete Phone Clone Card
            item {
                Spacer(Modifier.height(tokens.sectionSpacing))
                Box(modifier = Modifier.padding(horizontal = tokens.horizontalPadding)) {
                    TactileCard(
                        onClick = onPhoneCloneClick,
                        modifier = Modifier.testTag("home_phone_clone_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(tokens.accentStart, BrandSky))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = "Phone Clone",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Phone Clone",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Transfer contacts, SMS, call logs, apps & media to your new phone",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = onPhoneCloneClick,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text("Clone", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Unified Swift Backup + Telegram Encrypted Cloud Backup Card
            item {
                Spacer(Modifier.height(tokens.sectionSpacing))
                Box(modifier = Modifier.padding(horizontal = tokens.horizontalPadding)) {
                    TactileCard(
                        onClick = onBackupClick,
                        modifier = Modifier.testTag("home_swift_backup_banner")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(listOf(MintSuccess, Color(0xFF059669)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Backup,
                                        contentDescription = "SwitchClone Backup & Cloud",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "SwitchClone Backup & Cloud",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        TactileStampPill(
                                            text = backupAccessMode.badge,
                                            backgroundColor = if (backupAccessMode == BackupAccessMode.ROOT)
                                                MintSuccess.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = if (backupAccessMode == BackupAccessMode.ROOT)
                                                MintSuccess else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "Encrypted Telegram cloud + local Root/Non-Root apps, settings, media & files",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = onBackupClick,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MintSuccess,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("Open", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (telegramLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                        contentDescription = null,
                                        tint = if (telegramLinked) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (telegramLinked)
                                            "Telegram Cloud linked ($telegramChatLabel) • AES-256 encrypted"
                                        else "Tap to link Telegram Cloud for encrypted remote backup & restore",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
private fun HeroCircleAction(
    label: String,
    sublabel: String,
    icon: ImageVector,
    iconTint: Color,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.93f else 1f,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.7f),
        label = "heroScale"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = Color.White),
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(72.dp)
                .border(3.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = sublabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.88f)
        )
    }
}
