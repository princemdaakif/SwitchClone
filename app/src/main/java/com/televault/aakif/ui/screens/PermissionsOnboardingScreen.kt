package com.televault.aakif.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.RecoveryPhraseManager
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.TelegramMtprotoAuthStage
import com.televault.aakif.backup.TelegramMtprotoAuthUiState
import com.televault.aakif.permissions.PermissionGroupId
import com.televault.aakif.permissions.PermissionItemUi
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import kotlinx.coroutines.launch

/**
 * First-launch onboarding:
 *   Step 0 (First Launch Only): 4-slide Privacy & Feature Walkthrough
 *   Step 1: Connect Telegram account (Phone -> Verification Code -> 2FA if enabled)
 *   Step 2: Vault Recovery Key (Asked ONCE per Telegram account — skipped forever for same account)
 *   Step 3: Quick Permissions Checklist (Media, Notifications, Battery, Optional Shizuku)
 */
@Composable
fun PermissionsOnboardingScreen(
    permissions: List<PermissionItemUi>,
    onboardingCompleted: Boolean = false,
    telegramLinked: Boolean = false,
    recoveryKeyConfigured: Boolean = false,
    needsVaultPasswordForAccount: Boolean = false,
    authState: TelegramMtprotoAuthUiState = TelegramMtprotoAuthUiState(),
    shizukuStatus: ShizukuEngineStatus = ShizukuEngineStatus(),
    startAtPermissionsStep: Boolean = false,
    onIntroTourCompleted: () -> Unit = {},
    onSendCode: (phone: String) -> Unit = {},
    onVerifyOtp: (otp: String) -> Unit = {},
    onVerify2fa: (pw2fa: String) -> Unit = {},
    onResetAuth: () -> Unit = {},
    onSaveRecoveryKey: (secret: String, recoveryType: String) -> Unit = { _, _ -> },
    onRefreshPermissions: () -> Unit,
    onRecheckShizuku: () -> Unit = {},
    onContinueToHome: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var step by remember(startAtPermissionsStep, onboardingCompleted) {
        mutableIntStateOf(
            when {
                startAtPermissionsStep -> 3
                !onboardingCompleted -> 0
                telegramLinked && recoveryKeyConfigured && !needsVaultPasswordForAccount -> 3
                telegramLinked -> 2
                else -> 1
            }
        )
    }

    LaunchedEffect(telegramLinked, recoveryKeyConfigured, needsVaultPasswordForAccount, onboardingCompleted) {
        if (telegramLinked && step == 1) {
            if (recoveryKeyConfigured && !needsVaultPasswordForAccount) {
                if (onboardingCompleted) {
                    onContinueToHome()
                } else {
                    step = 3
                }
            } else {
                step = 2
            }
        }
    }

    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val settingsReturnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        resumeTick++
        onRefreshPermissions()
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        resumeTick++
        onRefreshPermissions()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionManager.isAllFilesAccessGranted(context)) {
            runCatching {
                settingsReturnLauncher.launch(PermissionManager.buildAllFilesAccessIntent(context))
            }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        resumeTick++
        onRefreshPermissions()
    }

    val mediaGranted = remember(permissions, resumeTick) {
        permissions.any {
            (it.id == PermissionGroupId.STORAGE_MEDIA || it.id == PermissionGroupId.ALL_FILES_ACCESS) && it.isGranted
        } || PermissionManager.isMediaStorageGranted(context)
    }
    val notificationsGranted = remember(permissions, resumeTick) {
        permissions.firstOrNull { it.id == PermissionGroupId.NOTIFICATIONS }?.isGranted
            ?: PermissionManager.isNotificationsGranted(context)
    }
    val batteryUnrestricted = remember(permissions, resumeTick) {
        permissions.firstOrNull { it.id == PermissionGroupId.BATTERY_OPTIMIZATION }?.isGranted
            ?: PermissionManager.isBatteryOptimizationIgnored(context)
    }
    val shizukuConnected = shizukuStatus.activeMode != BackupAccessMode.STANDARD_NON_ROOT

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            if (step > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Step $step of 3",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "TeleVault",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { step / 3f },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Spacer(Modifier.height(20.dp))
            }

            AnimatedContent(
                targetState = step,
                label = "onboardingStep",
                modifier = Modifier.weight(1f)
            ) { currentStep ->
                when (currentStep) {
                    0 -> {
                        IntroWalkthroughSlides(
                            onFinish = {
                                onIntroTourCompleted()
                                step = if (telegramLinked) {
                                    if (recoveryKeyConfigured && !needsVaultPasswordForAccount) 3 else 2
                                } else 1
                            }
                        )
                    }
                    1 -> {
                        StepOneTelegramLogin(
                            authState = authState,
                            onSendCode = onSendCode,
                            onVerifyOtp = onVerifyOtp,
                            onVerify2fa = onVerify2fa,
                            onResetAuth = onResetAuth,
                            onSkipToNext = { step = 2 }
                        )
                    }
                    2 -> {
                        StepTwoVaultRecoveryKey(
                            onSaveKey = { secret, type ->
                                onSaveRecoveryKey(secret, type)
                                if (onboardingCompleted && startAtPermissionsStep.not() && mediaGranted) {
                                    onContinueToHome()
                                } else {
                                    step = 3
                                }
                            },
                            onSkipForNow = { step = 3 }
                        )
                    }
                    else -> {
                        StepThreeQuickPermissions(
                            mediaGranted = mediaGranted,
                            notificationsGranted = notificationsGranted,
                            batteryUnrestricted = batteryUnrestricted,
                            shizukuConnected = shizukuConnected,
                            onAllowMedia = {
                                val mediaPerms = PermissionManager.runtimeMediaPermissionsForDevice()
                                val missingRuntime = mediaPerms.any { !PermissionManager.hasRuntimePermission(context, it) }
                                if (missingRuntime) {
                                    mediaPermLauncher.launch(mediaPerms.toTypedArray())
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionManager.isAllFilesAccessGranted(context)) {
                                    runCatching {
                                        settingsReturnLauncher.launch(PermissionManager.buildAllFilesAccessIntent(context))
                                    }
                                } else {
                                    resumeTick++
                                    onRefreshPermissions()
                                }
                            },
                            onAllowNotifications = {
                                val notifPerms = PermissionManager.notificationPermissionsForDevice()
                                if (notifPerms.isNotEmpty()) {
                                    notifPermLauncher.launch(notifPerms.toTypedArray())
                                } else {
                                    resumeTick++
                                    onRefreshPermissions()
                                }
                            },
                            onAllowBattery = {
                                runCatching {
                                    settingsReturnLauncher.launch(PermissionManager.buildBatteryOptimizationIntent(context))
                                }
                            },
                            onCheckShizuku = onRecheckShizuku,
                            onFinish = {
                                resumeTick++
                                onRefreshPermissions()
                                onContinueToHome()
                            }
                        )
                    }
                }
            }
        }
    }
}

private data class IntroSlideData(
    val title: String,
    val body: String,
    val badge: String,
    val icon: ImageVector,
    val isPrimaryTrustSlide: Boolean = false
)

@Composable
private fun IntroWalkthroughSlides(
    onFinish: () -> Unit
) {
    val slides = remember {
        listOf(
            IntroSlideData(
                title = "Encrypted on Your Phone",
                body = "Encrypted on your phone, stored in your Telegram account (Saved Messages). Even the developer cannot read your backed-up files.",
                badge = "ENCRYPTED TELEGRAM VAULT",
                icon = Icons.Rounded.VerifiedUser,
                isPrimaryTrustSlide = true
            ),
            IntroSlideData(
                title = "Unlimited Personal Cloud & Daily Auto-Backup",
                body = "Google Drive & Photos-style timeline gallery with automatic daily backup to your personal Saved Messages.",
                badge = "UNLIMITED CLOUD",
                icon = Icons.Rounded.PhotoLibrary
            ),
            IntroSlideData(
                title = "All Apps, WhatsApp & System Backup",
                body = "Back up your installed apps, WhatsApp chats and media, and device settings with clean one-tap restore.",
                badge = "SMART DEVICE BACKUP",
                icon = Icons.Rounded.Apps
            ),
            IntroSlideData(
                title = "Locked Folder & Ultra-Fast Streaming",
                body = "Hide private files with PIN or Biometrics and stream large encrypted videos smoothly even on slow internet.",
                badge = "PRIVATE & INSTANT",
                icon = Icons.Rounded.Lock
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val pulseTransition = rememberInfiniteTransition(label = "shieldPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val ringAlpha by pulseTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringAlpha"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "TeleVault",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(
                onClick = onFinish,
                modifier = Modifier.testTag("intro_skip_button")
            ) {
                Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (slide.isPrimaryTrustSlide) {
                    val primary = MaterialTheme.colorScheme.primary
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(164.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = MintSuccess.copy(alpha = ringAlpha),
                                radius = size.minDimension * 0.48f,
                                style = Stroke(width = 4.dp.toPx())
                            )
                            drawCircle(
                                color = primary.copy(alpha = 0.10f),
                                radius = size.minDimension * 0.39f,
                                center = Offset(size.width / 2f, size.height / 2f)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MintSuccess.copy(alpha = 0.14f),
                            modifier = Modifier
                                .size(104.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = primary.copy(alpha = 0.32f),
                                    modifier = Modifier.size(64.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = slide.title,
                                    tint = MintSuccess,
                                    modifier = Modifier.size(46.dp)
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(112.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = slide.icon,
                                contentDescription = slide.title,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (slide.isPrimaryTrustSlide) {
                        MintSuccess.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    }
                ) {
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (slide.isPrimaryTrustSlide) MintSuccess else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = slide.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = slide.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Page dot indicators
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp)
        ) {
            repeat(slides.size) { index ->
                val active = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .height(8.dp)
                        .width(if (active) 24.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        val isLastSlide = pagerState.currentPage == slides.lastIndex
        Button(
            onClick = {
                if (isLastSlide) {
                    onFinish()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag(if (isLastSlide) "intro_get_started_button" else "intro_next_button")
        ) {
            Text(
                text = if (isLastSlide) "Get Started" else "Next",
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun StepOneTelegramLogin(
    authState: TelegramMtprotoAuthUiState,
    onSendCode: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onVerify2fa: (String) -> Unit,
    onResetAuth: () -> Unit,
    onSkipToNext: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var pw2fa by remember { mutableStateOf("") }

    val isBusy = authState.stage == TelegramMtprotoAuthStage.SENDING_CODE ||
        authState.stage == TelegramMtprotoAuthStage.VERIFYING_OTP ||
        authState.stage == TelegramMtprotoAuthStage.VERIFYING_2FA

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Welcome to TeleVault",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Sign in with Telegram to unlock unlimited, private cloud backup in your personal Saved Messages.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))

        if (!authState.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = authState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isBusy) {
                        TextButton(
                            onClick = {
                                when (authState.stage) {
                                    TelegramMtprotoAuthStage.PHONE_ENTRY -> onSendCode(phone)
                                    TelegramMtprotoAuthStage.OTP_ENTRY -> onVerifyOtp(otp)
                                    TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY -> onVerify2fa(pw2fa)
                                    else -> Unit
                                }
                            },
                            modifier = Modifier.testTag("onboarding_auth_retry_button")
                        ) {
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (isBusy) {
            val activeMessage = authState.progressMessage.ifBlank {
                when (authState.stage) {
                    TelegramMtprotoAuthStage.SENDING_CODE -> "Connecting to Telegram..."
                    TelegramMtprotoAuthStage.VERIFYING_OTP -> "Signing in & syncing vault..."
                    TelegramMtprotoAuthStage.VERIFYING_2FA -> "Signing in & syncing vault..."
                    else -> "Connecting..."
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeMessage,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        when (authState.stage) {
            TelegramMtprotoAuthStage.PHONE_ENTRY,
            TelegramMtprotoAuthStage.SENDING_CODE -> {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number with country code") },
                    placeholder = { Text("+91 9876543210") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_phone_input")
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onSendCode(phone) },
                    enabled = !isBusy && phone.trim().length >= 8,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_send_code_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Please wait...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
            }
            TelegramMtprotoAuthStage.OTP_ENTRY,
            TelegramMtprotoAuthStage.VERIFYING_OTP -> {
                Text(
                    text = "Enter the verification code sent to ${authState.phoneMasked}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = otp,
                    onValueChange = { otp = it },
                    label = { Text("Verification code") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onVerifyOtp(otp) },
                    enabled = !isBusy && otp.trim().length >= 4,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Verifying...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Verify Code", fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onResetAuth, enabled = !isBusy) { Text("Use a different number") }
            }
            TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
            TelegramMtprotoAuthStage.VERIFYING_2FA -> {
                Text(
                    text = "Two-step verification is enabled." + if (authState.passwordHint.isNotBlank()) " Hint: ${authState.passwordHint}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pw2fa,
                    onValueChange = { pw2fa = it },
                    label = { Text("Telegram 2FA password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onVerify2fa(pw2fa) },
                    enabled = !isBusy && pw2fa.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Unlocking...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Unlock Account", fontWeight = FontWeight.Bold)
                    }
                }
            }
            TelegramMtprotoAuthStage.AUTHENTICATED -> {
                Text("Connected!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MintSuccess)
            }
        }

        Spacer(Modifier.height(12.dp))
        TextButton(
            onClick = onSkipToNext,
            enabled = !isBusy,
            modifier = Modifier.testTag("onboarding_skip_telegram_button")
        ) {
            Text("Skip for now")
        }
    }
}

@Composable
private fun StepTwoVaultRecoveryKey(
    onSaveKey: (secret: String, recoveryType: String) -> Unit,
    onSkipForNow: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableIntStateOf(0) } // 0 = 12-word phrase, 1 = Password
    var phrase by remember { mutableStateOf(RecoveryPhraseManager.generate12WordPhrase()) }
    var phraseCopied by remember { mutableStateOf(false) }
    var phraseConfirmed by remember { mutableStateOf(false) }
    var vaultPassword by remember { mutableStateOf("") }
    var vaultPasswordConfirm by remember { mutableStateOf("") }

    val passwordValid = vaultPassword.trim().length >= 6 && vaultPassword == vaultPasswordConfirm

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Vault Recovery Key",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Protects your encrypted cloud files and lets you recover your folder index on a new phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("12-Word Phrase") }
                SegmentedButton(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Vault Password") }
            }

            Spacer(Modifier.height(16.dp))

            if (mode == 0) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = phrase,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(phrase))
                                    phraseCopied = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recovery_copy_phrase_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (phraseCopied) "Copied" else "Copy")
                            }
                            IconButton(
                                onClick = {
                                    phrase = RecoveryPhraseManager.generate12WordPhrase()
                                    phraseCopied = false
                                    phraseConfirmed = false
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate phrase")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = phraseConfirmed,
                        onCheckedChange = { phraseConfirmed = it },
                        modifier = Modifier.testTag("recovery_phrase_confirm_checkbox")
                    )
                    Text(
                        text = "I saved this 12-word recovery phrase somewhere safe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                OutlinedTextField(
                    value = vaultPassword,
                    onValueChange = { vaultPassword = it },
                    label = { Text("Create Vault Password (6+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_password_input")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = vaultPasswordConfirm,
                    onValueChange = { vaultPasswordConfirm = it },
                    label = { Text("Confirm Vault Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (vaultPasswordConfirm.isNotEmpty() && vaultPassword != vaultPasswordConfirm) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Passwords do not match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (mode == 0) onSaveKey(phrase, "PHRASE_12")
                else onSaveKey(vaultPassword.trim(), "PASSWORD")
            },
            enabled = if (mode == 0) phraseConfirmed else passwordValid,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("recovery_save_continue_button")
        ) {
            Text("Save Key & Continue", fontWeight = FontWeight.Bold)
        }
        TextButton(
            onClick = onSkipForNow,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .testTag("recovery_skip_button")
        ) {
            Text("Set up later in Settings")
        }
    }
}

@Composable
private fun StepThreeQuickPermissions(
    mediaGranted: Boolean,
    notificationsGranted: Boolean,
    batteryUnrestricted: Boolean,
    shizukuConnected: Boolean,
    onAllowMedia: () -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowBattery: () -> Unit,
    onCheckShizuku: () -> Unit,
    onFinish: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Quick Permissions",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Allow only what you need so TeleVault can keep your photos, files, and backups safe.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))

            SimplePermissionRow(
                icon = Icons.Rounded.PermMedia,
                title = "Storage & Media Access",
                reason = "To back up photos, videos, and files.",
                granted = mediaGranted,
                actionLabel = "Allow",
                onClick = onAllowMedia
            )
            SimplePermissionRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Notifications",
                reason = "For smooth background backup progress.",
                granted = notificationsGranted,
                actionLabel = "Allow",
                onClick = onAllowNotifications
            )
            SimplePermissionRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Background Battery Unrestricted",
                reason = "So Daily Auto-Backup runs reliably.",
                granted = batteryUnrestricted,
                actionLabel = "Allow",
                onClick = onAllowBattery
            )
            SimplePermissionRow(
                icon = Icons.Rounded.Shield,
                title = "Shizuku / ADB (Optional)",
                reason = "For full System Settings restore & silent app installs.",
                granted = shizukuConnected,
                actionLabel = "Skip for now",
                onClick = onCheckShizuku,
                isOptional = true
            )
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onFinish,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("skip_setup_button")
        ) {
            Text("Start Using TeleVault", fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SimplePermissionRow(
    icon: ImageVector,
    title: String,
    reason: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    isOptional: Boolean = false
) {
    val tokens = LocalAppDesignTokens.current
    val haptics = LocalHapticFeedback.current
    var previousGranted by remember { mutableStateOf(granted) }
    LaunchedEffect(granted) {
        if (!previousGranted && granted) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousGranted = granted
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            VaultTintedIconBox(
                icon = icon,
                contentDescription = title,
                containerColor = if (granted) MintSuccess.copy(alpha = 0.14f) else tokens.iconBoxBg,
                tint = if (granted) MintSuccess else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            if (granted) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MintSuccess.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("permission_allowed_badge_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Allowed ✓",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MintSuccess,
                            maxLines = 1
                        )
                    }
                }
            } else if (isOptional) {
                TextButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
