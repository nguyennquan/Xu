package vn.nguyennquan.shopeevoucherhub.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import vn.nguyennquan.shopeevoucherhub.data.local.AppDatabase
import vn.nguyennquan.shopeevoucherhub.data.local.FavoriteVoucherEntity
import vn.nguyennquan.shopeevoucherhub.data.local.VoucherHistoryEntity
import vn.nguyennquan.shopeevoucherhub.data.local.toDomain
import vn.nguyennquan.shopeevoucherhub.data.local.toEntity
import vn.nguyennquan.shopeevoucherhub.domain.SaleCalendar
import vn.nguyennquan.shopeevoucherhub.domain.SaleEvent
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.Voucher
import vn.nguyennquan.shopeevoucherhub.domain.VoucherDeduper
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.toVnDate
import java.util.UUID

data class SaveSummary(val added: List<Voucher>, val updated: Int, val unchanged: Int)

/** Nguồn dữ liệu duy nhất của giao diện. Mọi thứ đọc từ database trên máy nên app dùng được khi không có mạng. */
class VoucherRepository(private val db: AppDatabase, private val clock: () -> Long) {
    /** Gọi sau mỗi thay đổi có thể làm lệch lịch nhắc. */
    var onChanged: () -> Unit = {}

    val items: Flow<List<VoucherItem>> = db.vouchers().observeAll().map { rows -> rows.map { it.toDomain() } }

    fun item(id: String): Flow<VoucherItem?> = db.vouchers().observe(id).map { it?.toDomain() }
    fun history(id: String): Flow<List<VoucherHistoryEntity>> = db.wallet().observeHistory(id)
    suspend fun allItems(): List<VoucherItem> = db.vouchers().getAll().map { it.toDomain() }

    /** Thêm hoặc gộp hàng loạt, có loại trùng. [complete] = true thì voucher vắng mặt được coi là nguồn đã gỡ. */
    suspend fun ingest(
        infos: List<VoucherInfo>,
        source: SourceId,
        sourceName: String,
        verification: Verification,
        complete: Boolean = false,
    ): SaveSummary {
        val now = clock()
        val summary = db.withTransaction {
            val existing = db.vouchers().getAll().map { it.voucher.toDomain() }
            val deduper = VoucherDeduper(existing)
            val originals = existing.associateBy { it.id }
            val changed = LinkedHashMap<String, Voucher>()
            val seen = HashSet<String>()
            infos.forEach { info ->
                val old = deduper.find(info, source)
                val result = if (old == null) {
                    Voucher(UUID.randomUUID().toString(), info, source, sourceName, verification, now, now)
                } else {
                    VoucherDeduper.merge(old, info, source, sourceName, verification, now)
                }
                seen += result.id
                if (result != old) {
                    changed[result.id] = result
                    deduper.add(result)
                }
            }
            if (complete) {
                existing.filter { it.source == source && it.id !in seen && !it.info.unavailable }.forEach {
                    changed[it.id] = it.copy(info = it.info.copy(unavailable = true), updatedAt = now)
                }
            }
            db.vouchers().upsert(changed.values.map { it.toEntity() })
            val (added, updated) = changed.values.partition { it.id !in originals }
            record(added, "Thêm từ $sourceName", now)
            record(updated, "Cập nhật từ $sourceName", now)
            SaveSummary(added, updated.size, seen.size - changed.keys.count { it in seen })
        }
        onChanged()
        return summary
    }

    /** Lưu từ form. Sửa voucher có sẵn thì ghi đè đúng những gì người dùng nhập, kể cả khi họ xóa trống một trường. */
    suspend fun saveManual(id: String?, info: VoucherInfo, verification: Verification): String {
        val now = clock()
        val old = id?.let { db.vouchers().get(it)?.toDomain() }
        if (old == null) {
            val summary = ingest(listOf(info), SourceId.MANUAL, "Nhập tay", verification)
            return summary.added.firstOrNull()?.id
                ?: VoucherDeduper(allItems().map { it.voucher }).find(info, SourceId.MANUAL)!!.id
        }
        db.withTransaction {
            val edited = old.copy(
                info = info.copy(externalId = old.info.externalId),
                source = if (old.source == SourceId.DEMO) SourceId.DEMO else SourceId.MANUAL,
                sourceName = if (old.source == SourceId.MANUAL || old.source == SourceId.DEMO) old.sourceName else "Bạn sửa từ ${old.sourceName}",
                verification = verification,
                updatedAt = now,
            )
            db.vouchers().upsert(listOf(edited.toEntity()))
            record(listOf(edited), "Bạn chỉnh sửa", now)
        }
        onChanged()
        return old.id
    }

    suspend fun delete(id: String) {
        val now = clock()
        db.withTransaction {
            val voucher = db.vouchers().get(id)?.toDomain() ?: return@withTransaction
            db.vouchers().delete(id)
            record(listOf(voucher), "Xóa", now)
        }
        onChanged()
    }

    suspend fun deleteExpired(walletOnly: Boolean): Int {
        val now = clock()
        val count = if (walletOnly) db.vouchers().deleteExpiredInWallet(now) else db.vouchers().deleteExpired(now)
        onChanged()
        return count
    }

    suspend fun deleteDemo(): Int = db.vouchers().deleteBySource(SourceId.DEMO).also { onChanged() }

    // ----- Ví cá nhân -----

    suspend fun toggleFavorite(id: String) {
        val now = clock()
        db.withTransaction {
            val title = db.vouchers().get(id)?.info?.title ?: return@withTransaction
            if (db.wallet().get(id) == null) {
                db.wallet().upsert(FavoriteVoucherEntity(id, addedAt = now))
                record(id, title, "Lưu vào ví", now)
            } else {
                db.wallet().delete(id)
                record(id, title, "Bỏ khỏi ví", now)
            }
        }
        onChanged()
    }

    suspend fun setSavedOnShopee(id: String, saved: Boolean) = updateWallet(
        id, if (saved) "Bạn xác nhận đã lưu trên Shopee" else "Bỏ đánh dấu đã lưu trên Shopee",
    ) { wallet, now -> wallet.copy(savedOnShopeeAt = if (saved) now else null) }

    suspend fun setUsed(id: String, used: Boolean) = updateWallet(
        id, if (used) "Đánh dấu đã sử dụng" else "Bỏ đánh dấu đã sử dụng",
    ) { wallet, now -> wallet.copy(usedAt = if (used) now else null) }

    suspend fun setNote(id: String, note: String) = updateWallet(id, null) { wallet, _ -> wallet.copy(note = note.take(1000)) }

    private suspend fun updateWallet(id: String, action: String?, change: (FavoriteVoucherEntity, Long) -> FavoriteVoucherEntity) {
        val now = clock()
        db.withTransaction {
            val title = db.vouchers().get(id)?.info?.title ?: return@withTransaction
            db.wallet().upsert(change(db.wallet().get(id) ?: FavoriteVoucherEntity(id, addedAt = now), now))
            if (action != null) record(id, title, action, now)
        }
        onChanged()
    }

    private suspend fun record(id: String, title: String, action: String, now: Long) =
        db.wallet().addHistory(listOf(VoucherHistoryEntity(voucherId = id, voucherTitle = title, action = action, at = now)))

    private suspend fun record(vouchers: List<Voucher>, action: String, now: Long) =
        db.wallet().addHistory(vouchers.map { VoucherHistoryEntity(voucherId = it.id, voucherTitle = it.info.title, action = action, at = now) })

    // ----- Lịch sale -----

    /** Bổ sung lịch dự kiến cho 13 tháng tới. Sự kiện đã có thì giữ nguyên. */
    suspend fun ensureCalendar() {
        db.events().insertMissing(SaleCalendar.generate(clock().toVnDate(), months = 13).map { it.toEntity() })
    }

    fun eventsFrom(from: Long): Flow<List<SaleEvent>> = db.events().observeFrom(from).map { list -> list.map { it.toDomain() } }
    suspend fun upcomingEvents(): List<SaleEvent> = db.events().getFrom(clock()).map { it.toDomain() }

    suspend fun addEvent(event: SaleEvent) {
        db.events().upsert(event.toEntity())
        onChanged()
    }

    suspend fun deleteEvent(id: String) {
        db.events().deleteCustom(id)
        onChanged()
    }
}
