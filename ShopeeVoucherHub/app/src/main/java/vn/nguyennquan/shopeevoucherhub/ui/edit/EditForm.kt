package vn.nguyennquan.shopeevoucherhub.ui.edit

import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.domain.ShopeeLink
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.formatNumber
import vn.nguyennquan.shopeevoucherhub.domain.parseMoney

enum class Field { TITLE, PERCENT, AMOUNT, MAX, MIN_ORDER, END, LINK }

/** Nội dung form ở dạng chữ, đúng như người dùng đang gõ. */
data class EditForm(
    val title: String = "",
    val code: String = "",
    val category: VoucherCategory = VoucherCategory.SHOPEE,
    val type: DiscountType = DiscountType.PERCENT,
    val percent: String = "",
    val amount: String = "",
    val maxDiscount: String = "",
    val minOrder: String = "",
    val startAt: Long? = null,
    val endAt: Long? = null,
    val conditions: String = "",
    val industry: String = "",
    val shop: String = "",
    val link: String = "",
    val confirmed: Boolean = false,
) {
    val usesPercent get() = type == DiscountType.PERCENT || type == DiscountType.COIN_CASHBACK || type == DiscountType.FREESHIP
    val usesAmount get() = type == DiscountType.FIXED || type == DiscountType.COIN_CASHBACK
    val usesMax get() = type != DiscountType.FIXED && type != DiscountType.OTHER

    private fun percentValue() = percent.trim().removeSuffix("%").trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 100 }

    fun errors(): Map<Field, String> = buildMap {
        if (title.isBlank() && code.isBlank()) put(Field.TITLE, "Nhập tên hoặc mã voucher")
        if (usesPercent && percent.isNotBlank() && percentValue() == null) put(Field.PERCENT, "Nhập số từ 1 đến 100")
        if (type == DiscountType.PERCENT && percent.isBlank()) put(Field.PERCENT, "Nhập tỷ lệ giảm")
        if (type == DiscountType.FIXED && amount.isBlank()) put(Field.AMOUNT, "Nhập số tiền giảm")
        fun money(field: Field, used: Boolean, value: String) {
            if (used && value.isNotBlank() && parseMoney(value) == null) put(field, "Ghi rõ đơn vị, ví dụ 99k hoặc 99000")
        }
        money(Field.AMOUNT, usesAmount, amount)
        money(Field.MAX, usesMax, maxDiscount)
        money(Field.MIN_ORDER, true, minOrder)
        if (startAt != null && endAt != null && startAt >= endAt) put(Field.END, "Phải sau thời điểm bắt đầu")
        if (link.isNotBlank() && !ShopeeLink.isValid(link)) put(Field.LINK, "Chỉ nhận link https của shopee.vn hoặc shp.ee")
    }

    fun toInfo(): VoucherInfo {
        val cleanCode = code.trim().uppercase().ifEmpty { null }
        return VoucherInfo(
            title = title.trim().ifEmpty { "Voucher $cleanCode" },
            code = cleanCode,
            category = category,
            discountType = type,
            discountPercent = if (usesPercent) percentValue() else null,
            discountAmount = if (usesAmount) parseMoney(amount) else null,
            maxDiscount = if (usesMax) parseMoney(maxDiscount) else null,
            minOrder = parseMoney(minOrder),
            startAt = startAt,
            endAt = endAt,
            conditions = conditions.trim().ifEmpty { null },
            industry = industry.trim().ifEmpty { null },
            shopName = shop.trim().ifEmpty { null },
            link = link.trim().ifEmpty { null },
        )
    }

    companion object {
        fun from(info: VoucherInfo, confirmed: Boolean) = EditForm(
            title = info.title,
            code = info.code.orEmpty(),
            category = info.category,
            type = info.discountType,
            percent = info.discountPercent?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.orEmpty(),
            amount = info.discountAmount?.let(::formatNumber).orEmpty(),
            maxDiscount = (info.maxDiscount ?: info.discountAmount.takeIf { info.discountType == DiscountType.FREESHIP })?.let(::formatNumber).orEmpty(),
            minOrder = info.minOrder?.let(::formatNumber).orEmpty(),
            startAt = info.startAt,
            endAt = info.endAt,
            conditions = info.conditions.orEmpty(),
            industry = info.industry.orEmpty(),
            shop = info.shopName.orEmpty(),
            link = info.link.orEmpty(),
            confirmed = confirmed,
        )
    }
}
