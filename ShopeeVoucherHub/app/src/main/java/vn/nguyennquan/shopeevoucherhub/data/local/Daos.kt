package vn.nguyennquan.shopeevoucherhub.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import vn.nguyennquan.shopeevoucherhub.domain.SourceId

@Dao
interface VoucherDao {
    @Transaction
    @Query("SELECT * FROM vouchers")
    fun observeAll(): Flow<List<VoucherRow>>

    @Transaction
    @Query("SELECT * FROM vouchers WHERE id = :id")
    fun observe(id: String): Flow<VoucherRow?>

    @Transaction
    @Query("SELECT * FROM vouchers")
    suspend fun getAll(): List<VoucherRow>

    @Query("SELECT * FROM vouchers WHERE id = :id")
    suspend fun get(id: String): VoucherEntity?

    /** Dùng Upsert, không dùng REPLACE: REPLACE xóa dòng cũ và kéo theo mất dữ liệu ví (ON DELETE CASCADE). */
    @Upsert
    suspend fun upsert(vouchers: List<VoucherEntity>)

    @Query("DELETE FROM vouchers WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM vouchers WHERE source = :source")
    suspend fun deleteBySource(source: SourceId): Int

    @Query("DELETE FROM vouchers WHERE endAt IS NOT NULL AND endAt <= :now")
    suspend fun deleteExpired(now: Long): Int

    @Query("DELETE FROM vouchers WHERE endAt IS NOT NULL AND endAt <= :now AND id IN (SELECT voucherId FROM favorite_vouchers)")
    suspend fun deleteExpiredInWallet(now: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<VoucherCategoryEntity>)

    @Query("SELECT * FROM voucher_categories ORDER BY sortOrder")
    suspend fun categories(): List<VoucherCategoryEntity>
}

@Dao
interface WalletDao {
    @Query("SELECT * FROM favorite_vouchers WHERE voucherId = :id")
    suspend fun get(id: String): FavoriteVoucherEntity?

    @Upsert
    suspend fun upsert(favorite: FavoriteVoucherEntity)

    @Query("DELETE FROM favorite_vouchers WHERE voucherId = :id")
    suspend fun delete(id: String)

    @Insert
    suspend fun addHistory(entries: List<VoucherHistoryEntity>)

    @Query("SELECT * FROM voucher_history WHERE voucherId = :id ORDER BY at DESC, id DESC LIMIT 50")
    fun observeHistory(id: String): Flow<List<VoucherHistoryEntity>>
}

@Dao
interface SaleEventDao {
    @Query("SELECT * FROM sale_events WHERE endAt >= :from ORDER BY startAt")
    fun observeFrom(from: Long): Flow<List<SaleEventEntity>>

    @Query("SELECT * FROM sale_events WHERE endAt >= :from ORDER BY startAt")
    suspend fun getFrom(from: Long): List<SaleEventEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(events: List<SaleEventEntity>)

    @Upsert
    suspend fun upsert(event: SaleEventEntity)

    @Query("DELETE FROM sale_events WHERE id = :id AND estimated = 0")
    suspend fun deleteCustom(id: String)
}

@Dao
interface SystemDao {
    @Insert
    suspend fun addLog(log: DataSourceLogEntity)

    @Query("SELECT * FROM data_source_logs ORDER BY at DESC, id DESC LIMIT 30")
    fun observeLogs(): Flow<List<DataSourceLogEntity>>

    @Query("DELETE FROM data_source_logs WHERE at < :before")
    suspend fun trimLogs(before: Long)

    @Query("SELECT * FROM user_settings")
    fun observeSettings(): Flow<List<UserSettingEntity>>

    @Query("SELECT * FROM user_settings")
    suspend fun getSettings(): List<UserSettingEntity>

    @Upsert
    suspend fun putSetting(setting: UserSettingEntity)

    @Query("SELECT `key` FROM sent_notices")
    suspend fun sentKeys(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSent(notices: List<SentNoticeEntity>)

    @Query("DELETE FROM sent_notices WHERE sentAt < :before")
    suspend fun trimSent(before: Long)
}
