package vn.nguyennquan.shopeevoucherhub.domain

import java.time.LocalDateTime

/** Dữ liệu dùng riêng cho unit test, không nằm trong APK. */
fun at(text: String): Long = LocalDateTime.parse(text).toVnMillis()

val NOW: Long = at("2026-12-10T12:00:00")
const val HOUR = 3_600_000L

fun voucher(
    info: VoucherInfo = VoucherInfo("Test"),
    id: String = info.title,
    source: SourceId = SourceId.MANUAL,
    verification: Verification = Verification.NONE,
    updatedAt: Long = NOW,
) = Voucher(id, info, source, "test", verification, NOW, updatedAt)

fun item(info: VoucherInfo, wallet: WalletState? = null, updatedAt: Long = NOW) =
    VoucherItem(voucher(info, updatedAt = updatedAt), wallet)

fun percent(title: String, percent: Double, max: Long?, min: Long? = 0) = VoucherInfo(
    title, discountType = DiscountType.PERCENT, discountPercent = percent, maxDiscount = max, minOrder = min,
    startAt = NOW - HOUR, endAt = NOW + HOUR,
)

fun fixed(title: String, amount: Long, min: Long? = 0) = VoucherInfo(
    title, discountType = DiscountType.FIXED, discountAmount = amount, minOrder = min, startAt = NOW - HOUR, endAt = NOW + HOUR,
)
