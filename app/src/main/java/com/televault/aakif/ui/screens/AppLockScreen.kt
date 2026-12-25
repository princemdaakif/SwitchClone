package com.televault.aakif.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.televault.aakif.ui.components.TactileActionButton
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.theme.LocalAppDesignTokens

@Composable
fun AppLockScreen(
    biometricPreferred: Boolean,
    hasPinConfigured: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    title: String = "TeleVault is Locked",
    subtitle: String = if (hasPinConfigured) "Enter your App Lock PIN or use biometrics"
    else "Verify device credentials to continue",
    onCancel: (() -> Unit)? = null,
    biometricOnly: Boolean = false
) {
    val context = LocalContext.current
    val tokens = LocalAppDesignTokens.current
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var biometricStatus by remember { mutableStateOf<String?>(null) }
    var showPinFallback by remember(biometricOnly, hasPinConfigured) {
        mutableStateOf(!biometricOnly && hasPinConfigured)
    }
    var activeCancellation by remember { mutableStateOf<CancellationSignal?>(null) }

    BackHandler(enabled = onCancel != null) {
        activeCancellation?.cancel()
        onCancel?.invoke()
    }

    DisposableEffect(Unit) {
        onDispose {
            activeCancellation?.cancel()
            activeCancellation = null
        }
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            biometricStatus = null
            onBiometricSuccess()
        } else {
            biometricStatus = "Authentication cancelled. Tap below to try again."
        }
    }

    val triggerBiometric: () -> Unit = {
        biometricStatus = null
        val promptTitle = if (onCancel != null) title else "Unlock TeleVault"
        val promptSubtitle = if (onCancel != null) {
            "Verify your identity to access private items"
        } else {
            "Verify your identity to access backups & transfers"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val useDeviceCredentialFallback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (biometricOnly || !hasPinConfigured)
            val canAuth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(BiometricManager::class.java)
                val authenticators = if (useDeviceCredentialFallback) {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                }
                bm?.canAuthenticate(authenticators) ?: BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE
            } else {
                BiometricManager.BIOMETRIC_SUCCESS
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                canAuth != BiometricManager.BIOMETRIC_SUCCESS
            ) {
                biometricStatus = when (canAuth) {
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                        "No fingerprint, face unlock, or screen lock is set up on this device."
                    BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                        "Biometric hardware is unavailable on this device."
                    BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                        "Biometric sensor is temporarily busy. Please try again."
                    else -> "Device authentication is currently unavailable."
                }
            } else {
                activeCancellation?.cancel()
                val cancelSignal = CancellationSignal()
                activeCancellation = cancelSignal
                runCatching {
                    val builder = BiometricPrompt.Builder(context)
                        .setTitle(promptTitle)
                        .setSubtitle(promptSubtitle)
                    if (useDeviceCredentialFallback) {
                        builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                    } else {
                        builder.setNegativeButton(
                            if (hasPinConfigured) "Use PIN" else "Cancel",
                            ContextCompat.getMainExecutor(context)
                        ) { _, _ ->
                            if (hasPinConfigured) showPinFallback = true
                        }
                    }
                    builder.build().authenticate(
                        cancelSignal,
                        ContextCompat.getMainExecutor(context),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                                activeCancellation = null
                                biometricStatus = null
                                onBiometricSuccess()
                            }

                            override fun onAuthenticationFailed() {
                                biometricStatus = "Not recognized. Try again."
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                activeCancellation = null
                                if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                                    biometricStatus = errString?.toString()?.takeIf { it.isNotBlank() }
                                        ?: "Authentication cancelled."
                                }
                            }
                        }
                    )
                }.onFailure { err ->
                    biometricStatus = err.message ?: "Unable to start biometric prompt."
                }
            }
        } else {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km?.createConfirmDeviceCredentialIntent(promptTitle, "Verify identity")
            if (intent != null) {
                deviceCredentialLauncher.launch(intent)
            } else {
                biometricStatus = "Set a screen lock in device settings to unlock Secure Locked Folder."
            }
        }
    }

    LaunchedEffect(biometricPreferred, biometricOnly) {
        if (biometricPreferred || biometricOnly) {
            triggerBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        TactileCard(
            modifier = Modifier.widthIn(max = 420.dp),
            cornerRadius = 24.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(tokens.accentStart, tokens.accentEnd))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (biometricOnly) Icons.Rounded.Fingerprint else Icons.Rounded.Lock,
                        contentDescription = if (biometricOnly) "Biometric protection" else "Locked",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                AnimatedVisibility(visible = biometricStatus != null) {
                    Text(
                        text = biometricStatus.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }

                if (showPinFallback && hasPinConfigured) {
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            if (it.length <= 8 && it.all(Char::isDigit)) {
                                pinInput = it
                                errorMsg = null
                            }
                        },
                        label = { Text("Enter PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_pin_input")
                    )

                    AnimatedVisibility(visible = errorMsg != null) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    TactileActionButton(
                        text = "Unlock",
                        onClick = {
                            if (!onVerifyPin(pinInput)) {
                                errorMsg = "Incorrect PIN. Try again."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_unlock_button")
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = triggerBiometric,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("app_lock_biometric_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Biometric / Screen Lock")
                    }
                } else {
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = triggerBiometric,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_lock_biometric_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Unlock with Biometrics",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (biometricOnly && hasPinConfigured) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = { showPinFallback = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("app_lock_use_pin_button")
                        ) {
                            Text("Use App PIN instead")
                        }
                    }
                }

                if (onCancel != null) {
                    TextButton(
                        onClick = {
                            activeCancellation?.cancel()
                            onCancel()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("app_lock_cancel_button")
                    ) {
                        Text("Go Back")
                    }
                }
            }
        }
    }
}
