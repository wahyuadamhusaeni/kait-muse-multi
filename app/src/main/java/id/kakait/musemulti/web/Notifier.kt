package id.kakait.musemulti.web

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import id.kakait.musemulti.MainActivity
import id.kakait.musemulti.R

/** Notifikasi lokal pesan masuk dan approval tertunda per akun. */
object Notifier {
    const val EXTRA_ACCOUNT_ID = "kait_account_id"
    private const val CHANNEL_MESSAGES = "kait_messages"
    private const val CHANNEL_APPROVALS = "kait_approvals"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MESSAGES, "Pesan Masuk Muse",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Balasan baru dari akun Muse kamu" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_APPROVALS, "Persetujuan Muse",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Permintaan persetujuan yang menunggu tindakan" }
        )
    }

    fun notifyUnread(context: Context, accountId: String, accountName: String, count: Int) {
        show(
            context, CHANNEL_MESSAGES, accountId.hashCode() * 31 + 1,
            "Pesan baru di $accountName",
            if (count <= 1) "Ada balasan baru dari Muse."
            else "Ada $count pesan belum dibaca di Muse.",
            accountId
        )
    }

    fun notifyApprovals(context: Context, accountId: String, accountName: String, count: Int) {
        show(
            context, CHANNEL_APPROVALS, accountId.hashCode() * 31 + 2,
            "Persetujuan menunggu di $accountName",
            "$count permintaan persetujuan menunggu tindakanmu.",
            accountId
        )
    }

    private fun show(
        context: Context, channel: String, id: Int,
        title: String, text: String, accountId: String
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ACCOUNT_ID, accountId)
        }
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
