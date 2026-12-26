package com.aegises.app.service.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aegises.app.MainActivity
import com.aegises.app.R
import com.aegises.app.domain.model.MessageScanResult
import com.aegises.app.domain.model.VerdictLevel

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_THREATS = "aegises_threats"
        const val CHANNEL_SMS_INBOX = "aegises_sms_inbox"
        const val CHANNEL_ADVANCED_VPN = "aegises_local_vpn"
        const val EXTRA_OPEN_SCAN_ID = "extra_open_scan_id"
        const val EXTRA_OPEN_THREAD_ADDRESS = "extra_open_thread_address"
    }

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_THREATS,
                "Scam & Threat Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts when AEGISES detects a likely scam or suspicious message or link."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SMS_INBOX,
                "Incoming SMS & MMS",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Standard incoming SMS and MMS notifications when AEGISES is your default SMS app."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ADVANCED_VPN,
                "Local Domain Monitor (Advanced)",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent status notification while the local on-device VPN monitor is active."
            },
        )
    }

    @SuppressLint("MissingPermission")
    fun postThreatAlert(scanId: Long, result: MessageScanResult) {
        if (!canPostNotifications()) return
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SCAN_ID, scanId)
        }
        val pi = PendingIntent.getActivity(
            context,
            scanId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val simPrefix = if (result.isSimulated) "[Simulated] " else ""
        val title = "$simPrefix${result.verdict.displayName} (${result.score}/100)" +
            (result.sender?.let { " — $it" } ?: "")
        val topReason = result.reasons.firstOrNull()?.title ?: "Suspicious cues detected"
        val body = "$topReason. Tap to review reasons and safe next steps."

        val notif = NotificationCompat.Builder(context, CHANNEL_THREATS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(10000 + (scanId % 5000).toInt(), notif)
        }
    }

    @SuppressLint("MissingPermission")
    fun postIncomingSmsNotification(
        sender: String,
        body: String,
        verdict: VerdictLevel,
        score: Int,
        scanId: Long,
    ) {
        if (!canPostNotifications()) return
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_THREAD_ADDRESS, sender)
            putExtra(EXTRA_OPEN_SCAN_ID, scanId)
        }
        val pi = PendingIntent.getActivity(
            context,
            sender.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val badge = if (verdict.severityRank >= VerdictLevel.SUSPICIOUS.severityRank) {
            "[${verdict.displayName} $score/100] "
        } else {
            ""
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_SMS_INBOX)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$badge$sender")
            .setContentText(body.take(140))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(300)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(20000 + (sender.hashCode() and 0x3FFF), notif)
        }
    }

    fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}
