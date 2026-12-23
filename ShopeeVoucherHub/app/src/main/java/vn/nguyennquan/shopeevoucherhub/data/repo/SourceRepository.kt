package vn.nguyennquan.shopeevoucherhub.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.nguyennquan.shopeevoucherhub.data.local.DataSourceLogEntity
import vn.nguyennquan.shopeevoucherhub.data.local.SystemDao
import vn.nguyennquan.shopeevoucherhub.data.local.UserSettingEntity
import vn.nguyennquan.shopeevoucherhub.data.source.FetchResult
import vn.nguyennquan.shopeevoucherhub.data.source.RemoteVoucherSource
import vn.nguyennquan.shopeevoucherhub.data.source.SourceConfig
import vn.nguyennquan.shopeevoucherhub.data.source.VoucherSource
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.Voucher
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo

data class SourceState(val source: VoucherSource, val config: SourceConfig) {
    val ready get() = config.enabled && (!source.id.isRemote || !config.url.isNullOrBlank())
}

data class SyncReport(
    /** false: chưa có nguồn mạng nào được bật và cấu hình, nên không có gì để tải. */
    val attempted: Boolean,
    val added: List<Voucher> = emptyList(),
    val updated: Int = 0,
    val errors: List<String> = emptyList(),
)

class SourceDisabledException(source: SourceId) : Exception("Nguồn \"${source.label}\" đang tắt. Bật lại trong Cá nhân › Nguồn dữ liệu.")

class SourceRepository(
    private val sources: List<VoucherSource>,
    private val dao: SystemDao,
    private val vouchers: VoucherRepository,
    private val clock: () -> Long,
) {
    private val syncLock = Mutex()

    val states: Flow<List<SourceState>> = dao.observeSettings().map(::toStates)
    val logs: Flow<List<DataSourceLogEntity>> = dao.observeLogs()

    suspend fun currentStates(): List<SourceState> = toStates(dao.getSettings())

    private fun toStates(settings: List<UserSettingEntity>): List<SourceState> {
        val map = settings.associate { it.key to it.value }
        return sources.map { source ->
            SourceState(
                source,
                SourceConfig(
                    enabled = map["${source.id}.enabled"]?.toBooleanStrictOrNull() ?: source.enabledByDefault,
                    url = map["${source.id}.url"],
                ),
            )
        }
    }

    suspend fun setEnabled(id: SourceId, enabled: Boolean) = dao.putSetting(UserSettingEntity("$id.enabled", enabled.toString()))
    suspend fun setUrl(id: SourceId, url: String) = dao.putSetting(UserSettingEntity("$id.url", url.trim()))

    /** Nhận voucher do người dùng đưa vào, chỉ khi nguồn đó đang bật. */
    suspend fun ingestLocal(id: SourceId, infos: List<VoucherInfo>, sourceName: String): SaveSummary {
        if (currentStates().none { it.source.id == id && it.config.enabled }) throw SourceDisabledException(id)
        val summary = vouchers.ingest(infos, id, sourceName, Verification.NONE)
        log(id, true, summary.added.size, summary.updated, sourceName)
        return summary
    }

    /** Tải mọi nguồn mạng đang bật. Một nguồn lỗi không làm hỏng các nguồn còn lại, và không xóa dữ liệu đang có. */
    suspend fun sync(): SyncReport = syncLock.withLock {
        val active = currentStates().filter { it.ready && it.source is RemoteVoucherSource }
        if (active.isEmpty()) return SyncReport(attempted = false)
        val added = mutableListOf<Voucher>()
        val errors = mutableListOf<String>()
        var updated = 0
        for ((source, config) in active) {
            source as RemoteVoucherSource
            when (val result = source.fetch(config)) {
                FetchResult.NotConfigured -> Unit
                is FetchResult.Failure -> {
                    errors += "${source.id.label}: ${result.message}"
                    log(source.id, false, 0, 0, result.message)
                }
                is FetchResult.Success -> {
                    val file = result.file
                    val summary = vouchers.ingest(
                        file.drafts.map { it.info }, source.id, result.sourceName,
                        if (source.confirmsVouchers) Verification.SOURCE else Verification.NONE,
                        // Có dòng lỗi thì không chắc voucher vắng mặt là do bị gỡ.
                        complete = file.complete && file.errors.isEmpty(),
                    )
                    added += summary.added
                    updated += summary.updated
                    val note = if (file.errors.isEmpty()) "" else ", bỏ qua ${file.errors.size} dòng lỗi"
                    log(source.id, true, summary.added.size, summary.updated, result.sourceName + note)
                }
            }
        }
        SyncReport(attempted = true, added, updated, errors)
    }

    private suspend fun log(id: SourceId, success: Boolean, added: Int, updated: Int, message: String) {
        val now = clock()
        dao.addLog(DataSourceLogEntity(source = id, at = now, success = success, added = added, updated = updated, message = message))
        dao.trimLogs(now - 90L * 24 * 3600 * 1000)
    }
}
