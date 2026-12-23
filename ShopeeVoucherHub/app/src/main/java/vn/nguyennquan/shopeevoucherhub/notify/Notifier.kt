package vn.nguyennquan.shopeevoucherhub.notify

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
import vn.nguyennquan.shopeevoucherhub.MainActivity
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.domain.Notice
import vn.nguyennquan.shopeevoucherhub.domain.NoticeGroup

/** Hiển thị lời nhắc. Mỗi nhóm có kênh riêng để người dùng chỉnh thêm trong Cài đặt của Android. */
class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        manager.createNotificationChannels(
            NoticeGroup.entries.map { group ->
                NotificationChannel(group.name, group.label, NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = group.description }
            }
        )
    }

    fun canPost(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && manager.areNotificationsEnabled()
    }

    /** Nhiều lời nhắc cùng nhóm được gộp thành một thông báo để không làm phiền. */
    @SuppressLint("MissingPermission") // canPost() đã kiểm tra quyền
    fun post(notices: List<Notice>) {
        if (!canPost()) return
        notices.groupBy { it.group }.forEach { (group, items) ->
            if (items.size <= MAX_SEPARATE) {
                items.forEach { manager.notify(it.key, 1, build(group, it.title, it.text, it.voucherId)) }
            } else {
                val lines = items.map { it.title }
                manager.notify("group:$group", 1, build(group, "${group.label}: ${items.size} mục", lines.first(), null, lines))
            }
        }
    }

    private fun build(group: NoticeGroup, title: String, text: String, voucherId: String?, lines: List<String> = emptyList()) =
        NotificationCompat.Builder(context, group.name)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(
                if (lines.isEmpty()) NotificationCompat.BigTextStyle().bigText(text)
                else NotificationCompat.InboxStyle().also { style -> lines.take(6).forEach(style::addLine) }
            )
            .setContentIntent(openApp(voucherId))
            .setAutoCancel(true)
            .build()

    private fun openApp(voucherId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_VOUCHER_ID, voucherId)
        return PendingIntent.getActivity(
            context, voucherId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val MAX_SEPARATE = 3
    }
}
