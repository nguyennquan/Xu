package vn.nguyennquan.shopeevoucherhub.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import vn.nguyennquan.shopeevoucherhub.container
import vn.nguyennquan.shopeevoucherhub.data.local.SentNoticeEntity
import vn.nguyennquan.shopeevoucherhub.data.local.SystemDao
import vn.nguyennquan.shopeevoucherhub.data.prefs.AppPrefs
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceRepository
import vn.nguyennquan.shopeevoucherhub.data.repo.VoucherRepository
import vn.nguyennquan.shopeevoucherhub.domain.NoticePlanner
import vn.nguyennquan.shopeevoucherhub.domain.Voucher
import java.util.concurrent.TimeUnit

/**
 * Lập lịch nhắc. App không chạy nền liên tục: mỗi lần chỉ hẹn một công việc tại mốc nhắc gần nhất.
 * WorkManager có thể chạy trễ vài phút khi máy đang tiết kiệm pin, nên app không hứa đúng từng giây.
 */
class Reminders(
    private val context: Context,
    private val vouchers: VoucherRepository,
    private val sources: SourceRepository,
    private val system: SystemDao,
    private val prefs: AppPrefs,
    private val notifier: Notifier,
    private val clock: () -> Long,
) {
    private val work get() = WorkManager.getInstance(context)

    /** Tính lại mốc nhắc gần nhất sau khi dữ liệu hoặc cài đặt thay đổi. */
    suspend fun reschedule() = scheduleNext(ExistingWorkPolicy.REPLACE)

    suspend fun sendDue() {
        val now = clock()
        val due = NoticePlanner.due(plan(now), system.sentKeys().toSet(), now)
        // Chưa có quyền thì không đánh dấu đã gửi, để lời nhắc còn hiệu lực khi người dùng cấp quyền.
        if (due.isNotEmpty() && notifier.canPost()) {
            notifier.post(due)
            system.markSent(due.map { SentNoticeEntity(it.key, now) })
        }
        system.trimSent(now - TimeUnit.DAYS.toMillis(60))
        // Nối tiếp thay vì thay thế, vì REPLACE sẽ hủy chính worker đang chạy.
        scheduleNext(ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    suspend fun announce(added: List<Voucher>) {
        notifier.post(NoticePlanner.afterSync(added, prefs.settings.first().notices, clock()))
    }

    private suspend fun plan(now: Long) =
        NoticePlanner.plan(vouchers.allItems(), vouchers.upcomingEvents(), prefs.settings.first().notices, now)

    private suspend fun scheduleNext(policy: ExistingWorkPolicy) {
        val now = clock()
        val plan = plan(now)
        val overdue = NoticePlanner.due(plan, system.sentKeys().toSet(), now).isNotEmpty() && notifier.canPost()
        val next = if (overdue) now else NoticePlanner.nextFireAt(plan, now)
        if (next == null) {
            if (policy == ExistingWorkPolicy.REPLACE) work.cancelUniqueWork(REMINDERS)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay((next - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(REMINDERS, policy, request)
    }

    /** Đồng bộ nền chỉ tồn tại khi có ít nhất một nguồn mạng đang bật và đã cấu hình. */
    suspend fun updateSyncSchedule() {
        if (sources.currentStates().none { it.ready && it.source.id.isRemote }) {
            work.cancelUniqueWork(SYNC)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        work.enqueueUniquePeriodicWork(
            SYNC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(constraints).build(),
        )
    }

    companion object {
        const val REMINDERS = "reminders"
        const val SYNC = "source-sync"
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.container.reminders.sendDue()
        return Result.success()
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.container
        container.vouchers.ensureCalendar()
        val report = container.sources.sync()
        container.reminders.announce(report.added)
        return if (report.errors.isNotEmpty() && report.added.isEmpty() && runAttemptCount < 2) Result.retry() else Result.success()
    }
}
