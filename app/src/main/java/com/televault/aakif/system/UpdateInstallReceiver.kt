package com.televault.aakif.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.televault.aakif.util.ApkInstallState
import com.televault.aakif.util.UpdateChecker

/**
 * Receives Android PackageInstaller session commit callbacks for in-place TeleVault updates.
 * - Launches the system update confirmation dialog when the OS requires user action.
 * - Reports clean status messages back to [UpdateChecker.installState].
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { err ->
                            UpdateChecker.emitInstallState(
                                ApkInstallState.Error(err.message ?: "Unable to launch system update installer.")
                            )
                        }
                    UpdateChecker.emitInstallState(ApkInstallState.AwaitingConfirmation)
                } else {
                    UpdateChecker.emitInstallState(
                        ApkInstallState.Error("System update confirmation dialog unavailable.")
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                UpdateChecker.emitInstallState(ApkInstallState.Installed)
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                UpdateChecker.emitInstallState(
                    ApkInstallState.Error(
                        "Signing key mismatch with installed TeleVault. Ensure GitHub Secrets has your consistent RELEASE_KEYSTORE_BASE64 key for seamless updates without uninstalling."
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                UpdateChecker.emitInstallState(
                    ApkInstallState.Error("Not enough storage space to install this update.")
                )
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateChecker.emitInstallState(ApkInstallState.Error("Update installation was cancelled."))
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                UpdateChecker.emitInstallState(
                    ApkInstallState.Error("This APK is incompatible with your device or CPU architecture.")
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                UpdateChecker.emitInstallState(
                    ApkInstallState.Error("Update APK appears corrupted or invalid. Please retry download.")
                )
            }

            else -> {
                UpdateChecker.emitInstallState(
                    ApkInstallState.Error(message.ifBlank { "Update installation failed (code $status)." })
                )
            }
        }
    }
}
