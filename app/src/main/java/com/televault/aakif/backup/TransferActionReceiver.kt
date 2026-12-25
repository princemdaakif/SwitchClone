package com.televault.aakif.backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles inline Pause / Resume / Retry / Cancel actions from the TeleVault
 * transfer progress and failure notifications without forcing app foregrounding.
 */
class TransferActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val transferId = intent.getStringExtra(CloudTransferManager.EXTRA_TRANSFER_ID).orEmpty()
        val direction = intent.getStringExtra(CloudTransferManager.EXTRA_TRANSFER_DIRECTION).orEmpty()
        CloudTransferManager.dispatchNotificationAction(
            action = action,
            transferId = transferId,
            directionName = direction
        )
    }
}
