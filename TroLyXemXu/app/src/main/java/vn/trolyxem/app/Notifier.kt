package vn.trolyxem.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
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

/** Tạo kênh và nội dung thông báo. */
class Notifier(private val context: Context) {

    companion object {
        const val CHANNEL_SESSION = "session"   // thông báo thường trực (im lặng)
        const val CHANNEL_ALERT = "alert"       // thông báo khi chuyển giai đoạn (có chuông/rung)
        const val ID_ONGOING = 1
        const val ID_ALERT = 2

        fun canPostNotifications(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
    }

    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SESSION, "Phiên đang chạy", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Đồng hồ đếm ngược và trạng thái hiện tại"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "Nhắc chuyển giai đoạn", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Báo khi hết 60 phút Drama, khi cần chuyển video, khi đến lúc nhận xu"
                enableVibration(true)
            }
        )
    }

    // ---------- PendingIntent ----------

    private fun serviceAction(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            context, requestCode,
            Intent(context, SessionService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            context, 100,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Mở ứng dụng Shopee (nếu đã cài), không thì mở app này. */
    private fun openShopeeIntent(): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(Config.SHOPEE_PACKAGE)
            ?: return openAppIntent()
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context, 101, launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    // ---------- Thông báo thường trực ----------

    fun buildOngoing(s: SessionState): Notification {
        val title = s.phase.label + if (s.paused) " (tạm dừng)" else ""
        val text = if (s.paused && s.hasTimer) "Còn ${TimeFormat.mmss(s.remainingMs)} – ${s.message}" else s.message
        val b = NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent())

        if (s.hasTimer && !s.paused) {
            // Hệ thống tự vẽ đồng hồ đếm ngược, app không cần cập nhật thông báo mỗi giây.
            b.setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() + s.remainingMs)
        } else {
            b.setShowWhen(false)
        }

        when {
            s.awaitingAnswer -> {
                b.addAction(0, "Có nhiệm vụ", serviceAction(SessionService.ACTION_ANSWER_YES, 1))
                b.addAction(0, "Không có", serviceAction(SessionService.ACTION_ANSWER_NO, 2))
                b.addAction(0, "Dừng", serviceAction(SessionService.ACTION_STOP, 3))
            }
            s.phase == Phase.WAITING_CLAIM -> {
                b.addAction(0, "Đã nhận xu", serviceAction(SessionService.ACTION_CLAIMED, 4))
                b.addAction(0, "Mở Shopee", openShopeeIntent())
                b.addAction(0, "Dừng", serviceAction(SessionService.ACTION_STOP, 3))
            }
            else -> {
                if (s.paused) b.addAction(0, "Tiếp tục", serviceAction(SessionService.ACTION_RESUME, 5))
                else b.addAction(0, "Tạm dừng", serviceAction(SessionService.ACTION_PAUSE, 6))
                b.addAction(0, "Mở Shopee", openShopeeIntent())
                b.addAction(0, "Dừng", serviceAction(SessionService.ACTION_STOP, 3))
            }
        }
        return b.build()
    }

    @SuppressLint("MissingPermission") // đã kiểm tra bằng canPostNotifications()
    fun updateOngoing(s: SessionState) {
        if (!canPostNotifications(context)) return
        try {
            manager.notify(ID_ONGOING, buildOngoing(s))
        } catch (_: SecurityException) {
        }
    }

    // ---------- Thông báo nhắc (có chuông) ----------

    /**
     * @param withClaimAction thêm nút "Đã nhận xu" (bấm được ngay trên thông báo khi đang ở Shopee).
     * @param withAnswerActions thêm nút "Có nhiệm vụ"/"Không có".
     * @param openApp bấm vào thông báo sẽ mở app này (mặc định mở Shopee).
     */
    @SuppressLint("MissingPermission") // đã kiểm tra bằng canPostNotifications()
    fun alert(
        title: String,
        text: String,
        withClaimAction: Boolean = false,
        withAnswerActions: Boolean = false,
        openApp: Boolean = false
    ) {
        if (!canPostNotifications(context)) return
        val b = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(if (openApp) openAppIntent() else openShopeeIntent())
        if (withClaimAction) {
            b.addAction(0, "Đã nhận xu", serviceAction(SessionService.ACTION_CLAIMED, 14))
        }
        if (withAnswerActions) {
            b.addAction(0, "Có nhiệm vụ", serviceAction(SessionService.ACTION_ANSWER_YES, 11))
            b.addAction(0, "Không có", serviceAction(SessionService.ACTION_ANSWER_NO, 12))
        }
        try {
            manager.notify(ID_ALERT, b.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelAlert() = manager.cancel(ID_ALERT)

    fun cancelAll() {
        manager.cancel(ID_ALERT)
        manager.cancel(ID_ONGOING)
    }
}
