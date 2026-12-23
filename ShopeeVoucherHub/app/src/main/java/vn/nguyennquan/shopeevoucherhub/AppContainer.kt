package vn.nguyennquan.shopeevoucherhub

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import vn.nguyennquan.shopeevoucherhub.data.local.AppDatabase
import vn.nguyennquan.shopeevoucherhub.data.prefs.AppPrefs
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceRepository
import vn.nguyennquan.shopeevoucherhub.data.repo.VoucherRepository
import vn.nguyennquan.shopeevoucherhub.data.source.AuthorizedPartnerSource
import vn.nguyennquan.shopeevoucherhub.data.source.FeedClient
import vn.nguyennquan.shopeevoucherhub.data.source.FileImportSource
import vn.nguyennquan.shopeevoucherhub.data.source.ManualVoucherSource
import vn.nguyennquan.shopeevoucherhub.data.source.OfficialShopeeSource
import vn.nguyennquan.shopeevoucherhub.data.source.PublicPromotionSource
import vn.nguyennquan.shopeevoucherhub.demo.DemoData
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.VoucherQuery
import vn.nguyennquan.shopeevoucherhub.notify.Notifier
import vn.nguyennquan.shopeevoucherhub.notify.Reminders
import vn.nguyennquan.shopeevoucherhub.share.IncomingContent

/** Mở form với dữ liệu điền sẵn từ một bản nháp đang chờ nhập. */
class EditRequest(val info: VoucherInfo, val onSaved: () -> Unit)

/** Tạo và nối các thành phần (dependency injection thủ công, đủ dùng cho app một module). */
class AppContainer(
    val context: Context,
    val db: AppDatabase = AppDatabase.create(context),
    val prefs: AppPrefs = AppPrefs(context),
    feedClient: FeedClient = FeedClient(context.cacheDir),
    val clock: () -> Long = System::currentTimeMillis,
) {
    val manualSource = ManualVoucherSource()
    val fileSource = FileImportSource()
    val vouchers = VoucherRepository(db, clock)
    val sources = SourceRepository(
        listOf(
            OfficialShopeeSource(feedClient), AuthorizedPartnerSource(feedClient), PublicPromotionSource(feedClient),
            manualSource, fileSource,
        ),
        db.system(), vouchers, clock,
    )
    val notifier = Notifier(context)
    val reminders = Reminders(context, vouchers, sources, db.system(), prefs, notifier, clock)

    // Trao đổi giữa các màn hình: nội dung chờ xử lý, bên nhận tự đặt lại null.
    val pendingImport = MutableStateFlow<IncomingContent?>(null)
    val pendingVoucherId = MutableStateFlow<String?>(null)
    val pendingQuery = MutableStateFlow<VoucherQuery?>(null)
    var editRequest: EditRequest? = null

    /** Thông điệp ngắn hiện ở cuối màn hình. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    @OptIn(FlowPreview::class)
    fun start() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val changes = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        vouchers.onChanged = { changes.tryEmit(Unit) }
        notifier.createChannels()
        scope.launch {
            // Bản Release không bao giờ giữ lại dữ liệu mẫu, kể cả khi cài đè lên bản Debug.
            if (!DemoData.AVAILABLE) vouchers.deleteDemo()
            vouchers.ensureCalendar()
            reminders.updateSyncSchedule()
            changes.tryEmit(Unit)
            changes.debounce(1_000).collect { reminders.reschedule() }
        }
    }
}
