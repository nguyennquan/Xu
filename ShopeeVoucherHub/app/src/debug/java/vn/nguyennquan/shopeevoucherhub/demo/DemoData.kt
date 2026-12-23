package vn.nguyennquan.shopeevoucherhub.demo

import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo

/** DATA DEMO: voucher giả để thử giao diện. File này chỉ được biên dịch vào bản Debug. */
object DemoData {
    const val AVAILABLE = true
    private const val HOUR = 3_600_000L

    fun vouchers(now: Long): List<VoucherInfo> {
        val hour = now - now % HOUR
        return listOf(
            VoucherInfo(
                "[DEMO] Giảm 15% toàn sàn", "DEMO-SAN15", VoucherCategory.PLATFORM, DiscountType.PERCENT,
                discountPercent = 15.0, maxDiscount = 150_000, minOrder = 300_000, startAt = hour - 5 * HOUR, endAt = hour + 9 * HOUR,
                conditions = "Dữ liệu mẫu để thử giao diện",
            ),
            VoucherInfo(
                "[DEMO] Giảm 50K đơn từ 500K", "DEMO-50K", VoucherCategory.SHOPEE, DiscountType.FIXED,
                discountAmount = 50_000, minOrder = 500_000, startAt = hour + 3 * HOUR, endAt = hour + 27 * HOUR,
            ),
            VoucherInfo(
                "[DEMO] Freeship Xtra đơn từ 0đ", "DEMO-SHIP", VoucherCategory.FREESHIP_XTRA, DiscountType.FREESHIP,
                maxDiscount = 25_000, minOrder = 0, startAt = hour - 24 * HOUR, endAt = hour + 72 * HOUR,
            ),
            VoucherInfo(
                "[DEMO] Hoàn 10% Xu ngành hàng Mẹ và Bé", "DEMO-XU10", VoucherCategory.INDUSTRY, DiscountType.COIN_CASHBACK,
                discountPercent = 10.0, maxDiscount = 40_000, minOrder = 150_000, startAt = hour - 48 * HOUR, endAt = hour + 120 * HOUR, industry = "Mẹ và Bé",
            ),
            VoucherInfo(
                "[DEMO] Shop thời trang giảm 8%", "DEMO-SHOP8", VoucherCategory.SHOP, DiscountType.PERCENT,
                discountPercent = 8.0, minOrder = 99_000, shopName = "Shop mẫu", industry = "Thời trang",
            ),
            VoucherInfo(
                "[DEMO] Voucher đã hết hạn", "DEMO-HET", VoucherCategory.SPECIAL, DiscountType.FIXED,
                discountAmount = 20_000, minOrder = 99_000, startAt = hour - 72 * HOUR, endAt = hour - 24 * HOUR,
            ),
        )
    }
}
