package vn.nguyennquan.shopeevoucherhub.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import vn.nguyennquan.shopeevoucherhub.domain.SaleEvent
import vn.nguyennquan.shopeevoucherhub.domain.SaleKind
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.Voucher
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.WalletState

@Entity(tableName = "voucher_categories")
data class VoucherCategoryEntity(@PrimaryKey val id: String, val label: String, val sortOrder: Int)

@Entity(
    tableName = "vouchers",
    foreignKeys = [ForeignKey(VoucherCategoryEntity::class, parentColumns = ["id"], childColumns = ["category"])],
    indices = [Index("category"), Index("code"), Index("endAt"), Index("source", "externalId")],
)
data class VoucherEntity(
    @PrimaryKey val id: String,
    @Embedded val info: VoucherInfo,
    val source: SourceId,
    val sourceName: String,
    val verification: Verification,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Ví cá nhân: có dòng ở đây nghĩa là người dùng đã lưu voucher vào ví của app. */
@Entity(
    tableName = "favorite_vouchers",
    foreignKeys = [
        ForeignKey(VoucherEntity::class, parentColumns = ["id"], childColumns = ["voucherId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class FavoriteVoucherEntity(
    @PrimaryKey val voucherId: String,
    val addedAt: Long,
    /** Chỉ được đặt khi người dùng tự xác nhận đã lưu trên Shopee. */
    val savedOnShopeeAt: Long? = null,
    val usedAt: Long? = null,
    @ColumnInfo(defaultValue = "") val note: String = "",
)

/** Giữ lại cả khi voucher đã bị xóa, nên không có khóa ngoại và phải lưu kèm tên. */
@Entity(tableName = "voucher_history", indices = [Index("voucherId")])
data class VoucherHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val voucherId: String,
    val voucherTitle: String,
    val action: String,
    val at: Long,
)

@Entity(tableName = "sale_events", indices = [Index("startAt")])
data class SaleEventEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: SaleKind,
    val startAt: Long,
    val endAt: Long,
    val estimated: Boolean,
)

@Entity(tableName = "data_source_logs", indices = [Index("at")])
data class DataSourceLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: SourceId,
    val at: Long,
    val success: Boolean,
    val added: Int,
    val updated: Int,
    val message: String,
)

/** Cấu hình nguồn dữ liệu. Tùy chọn giao diện và thông báo nằm trong DataStore. */
@Entity(tableName = "user_settings")
data class UserSettingEntity(@PrimaryKey val key: String, val value: String)

/** Khóa của những lời nhắc đã gửi, để không nhắc lặp lại. */
@Entity(tableName = "sent_notices")
data class SentNoticeEntity(@PrimaryKey val key: String, val sentAt: Long)

data class VoucherRow(
    @Embedded val voucher: VoucherEntity,
    @Relation(parentColumn = "id", entityColumn = "voucherId") val favorite: FavoriteVoucherEntity?,
)

fun VoucherEntity.toDomain() = Voucher(id, info, source, sourceName, verification, createdAt, updatedAt)
fun Voucher.toEntity() = VoucherEntity(id, info, source, sourceName, verification, createdAt, updatedAt)
fun FavoriteVoucherEntity.toDomain() = WalletState(addedAt, savedOnShopeeAt, usedAt, note)
fun VoucherRow.toDomain() = VoucherItem(voucher.toDomain(), favorite?.toDomain())
fun SaleEventEntity.toDomain() = SaleEvent(id, name, kind, startAt, endAt, estimated)
fun SaleEvent.toEntity() = SaleEventEntity(id, name, kind, startAt, endAt, estimated)
