package vn.nguyennquan.shopeevoucherhub.domain

/** 10 danh mục voucher. [name] được lưu trong database nên không đổi tên hằng số. */
enum class VoucherCategory(val label: String) {
    PLATFORM("Toàn sàn"),
    SHOPEE("Voucher Shopee"),
    FREESHIP("Freeship"),
    FREESHIP_XTRA("Freeship Xtra"),
    SHOP("Cửa hàng"),
    BRAND("Thương hiệu"),
    INDUSTRY("Ngành hàng"),
    BANK("Thanh toán ngân hàng"),
    LIVE("Shopee Live"),
    SPECIAL("Chương trình đặc biệt");

    val isFreeship get() = this == FREESHIP || this == FREESHIP_XTRA
}

enum class DiscountType(val label: String) {
    PERCENT("Giảm theo %"),
    FIXED("Giảm tiền trực tiếp"),
    FREESHIP("Giảm phí vận chuyển"),
    COIN_CASHBACK("Hoàn Shopee Xu"),
    OTHER("Khác"),
}

/** Nguồn gốc dữ liệu. [trust] quyết định bản ghi nào được ghi đè khi trùng nhau. */
enum class SourceId(val label: String, val trust: Int, val isRemote: Boolean = false) {
    OFFICIAL("Shopee (chính thức)", 50, isRemote = true),
    PARTNER("Đối tác được cấp quyền", 40, isRemote = true),
    PUBLIC("Khuyến mãi công khai", 20, isRemote = true),
    MANUAL("Bạn tự nhập", 30),
    FILE("Nhập từ file", 20),
    DEMO("DATA DEMO", 0),
}

enum class Verification(val label: String) {
    SOURCE("Nguồn đã xác nhận"),
    USER("Bạn đã xác nhận"),
    NONE("Chưa xác minh"),
}

enum class VoucherStatus(val label: String) {
    UPCOMING("Sắp phát hành"),
    ACTIVE("Đang hoạt động"),
    EXPIRED("Đã hết hạn"),
    UNVERIFIED("Chưa rõ thời hạn"),
    UNAVAILABLE("Không còn khả dụng"),
}

/** Nội dung của một voucher. Trường nào nguồn không cung cấp thì để null, không suy đoán. */
data class VoucherInfo(
    val title: String,
    val code: String? = null,
    val category: VoucherCategory = VoucherCategory.SHOPEE,
    val discountType: DiscountType = DiscountType.OTHER,
    val discountPercent: Double? = null,
    val discountAmount: Long? = null,
    val maxDiscount: Long? = null,
    val minOrder: Long? = null,
    val startAt: Long? = null,
    val endAt: Long? = null,
    val conditions: String? = null,
    val industry: String? = null,
    val shopName: String? = null,
    val link: String? = null,
    /** ID do nguồn cấp, dùng để nhận ra cùng một voucher ở lần đồng bộ sau. */
    val externalId: String? = null,
    /** Nguồn báo voucher đã hết lượt hoặc bị thu hồi. */
    val unavailable: Boolean = false,
)

data class Voucher(
    val id: String,
    val info: VoucherInfo,
    val source: SourceId,
    /** Chi tiết nguồn: tên file, tên miền, hoặc cách nhập. */
    val sourceName: String,
    val verification: Verification,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Trạng thái cá nhân của người dùng với một voucher. */
data class WalletState(
    val addedAt: Long,
    val savedOnShopeeAt: Long? = null,
    val usedAt: Long? = null,
    val note: String = "",
)

data class VoucherItem(val voucher: Voucher, val wallet: WalletState?)

fun Voucher.statusAt(now: Long): VoucherStatus = when {
    info.unavailable -> VoucherStatus.UNAVAILABLE
    info.endAt != null && now >= info.endAt -> VoucherStatus.EXPIRED
    info.startAt != null && now < info.startAt -> VoucherStatus.UPCOMING
    info.endAt == null -> VoucherStatus.UNVERIFIED
    else -> VoucherStatus.ACTIVE
}

/** Mức giảm lớn nhất đã biết, dùng để sắp xếp. Null khi nguồn không nêu số tiền trần. */
val VoucherInfo.maxPotential: Long?
    get() = when (discountType) {
        DiscountType.FIXED -> discountAmount
        DiscountType.PERCENT, DiscountType.FREESHIP -> maxDiscount ?: discountAmount
        DiscountType.COIN_CASHBACK, DiscountType.OTHER -> null
    }
