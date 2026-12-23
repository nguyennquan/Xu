package vn.nguyennquan.shopeevoucherhub.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory

/**
 * Database riêng của Shopee Voucher Hub. Khi đổi cấu trúc bảng: tăng version, viết Migration và commit file
 * schema mới trong app/schemas. Không dùng fallbackToDestructiveMigration vì sẽ xóa voucher của người dùng.
 */
@Database(
    entities = [
        VoucherEntity::class, VoucherCategoryEntity::class, FavoriteVoucherEntity::class, VoucherHistoryEntity::class,
        SaleEventEntity::class, DataSourceLogEntity::class, UserSettingEntity::class, SentNoticeEntity::class,
    ],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vouchers(): VoucherDao
    abstract fun wallet(): WalletDao
    abstract fun events(): SaleEventDao
    abstract fun system(): SystemDao

    companion object {
        const val NAME = "shopee_voucher_hub.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).addCallback(SeedCategories).build()

        /** Bảng danh mục phải có dữ liệu trước voucher đầu tiên vì voucher có khóa ngoại trỏ tới đây. */
        val SeedCategories = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                VoucherCategory.entries.forEach {
                    db.execSQL(
                        "INSERT OR IGNORE INTO voucher_categories(id, label, sortOrder) VALUES (?, ?, ?)",
                        arrayOf<Any>(it.name, it.label, it.ordinal),
                    )
                }
            }
        }
    }
}
