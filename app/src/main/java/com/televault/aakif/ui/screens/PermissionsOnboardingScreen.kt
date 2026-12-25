package com.televault.aakif.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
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
import com.televault.aakif.ui.theme.MintSuccess

/**
 * Simple, welcoming Google-style 3-step first-launch onboarding:
 *   Step 1: Connect Telegram account (Phone -> Verification Code -> 2FA if enabled)
 *   Step 2: Vault Recovery Key (Vault Password OR 12-word recovery phrase)
 *   Step 3: Quick Permissions Checklist (Media, Notifications, Battery, Optional Shizuku)
 */
@Composable
fun PermissionsOnboardingScreen(
    permissions: List<PermissionItemUi>,
    telegramLinked: Boolean = false,
    recoveryKeyConfigured: Boolean = false,
    authState: TelegramMtprotoAuthUiState = TelegramMtprotoAuthUiState(),
    shizukuStatus: ShizukuEngineStatus = ShizukuEngineStatus(),
    startAtPermissionsStep: Boolean = false,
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
    var step by remember(startAtPermissionsStep) {
        mutableIntStateOf(
            when {
                startAtPermissionsStep -> 3
                telegramLinked && recoveryKeyConfigured -> 3
                telegramLinked -> 2
                else -> 1
            }
        )
    }

    LaunchedEffect(telegramLinked) {
        if (telegramLinked && step == 1) step = if (recoveryKeyConfigured) 3 else 2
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
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            // Simple 3-step indicator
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

            Spacer(Modifier.height(24.dp))

            AnimatedContent(
                targetState = step,
                label = "onboardingStep",
                modifier = Modifier.weight(1f)
            ) { currentStep ->
                when (currentStep) {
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
                                step = 3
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
    val haptics = LocalHapticFeedback.current
    var previousGranted by remember { mutableStateOf(granted) }
    LaunchedEffect(granted) {
        if (!previousGranted && granted) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousGranted = granted
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (granted) MintSuccess.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.primaryContainer
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (granted) MintSuccess else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MintSuccess.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("permission_allowed_badge_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
                TextButton(onClick = onClick) {
                    Text(actionLabel, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
