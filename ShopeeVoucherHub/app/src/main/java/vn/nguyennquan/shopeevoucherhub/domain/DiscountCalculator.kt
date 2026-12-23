package vn.nguyennquan.shopeevoucherhub.domain

data class OrderInput(val orderValue: Long, val shippingFee: Long? = null, val industry: String? = null)

sealed interface Estimate {
    /** [amount] là đồng, hoặc là số Xu khi [isCoins] = true. */
    data class Eligible(val amount: Long, val isCoins: Boolean, val notes: List<String>) : Estimate

    /** Đơn hàng không đáp ứng ít nhất một điều kiện đã biết. */
    data class NotEligible(val reasons: List<String>) : Estimate

    /** Nguồn không cung cấp đủ dữ liệu để tính. */
    data class Unknown(val reason: String) : Estimate
}

/** Tính mức tiết kiệm ƯỚC TÍNH cho từng voucher riêng lẻ. Không cộng dồn voucher. */
object DiscountCalculator {

    fun estimate(voucher: Voucher, order: OrderInput, now: Long): Estimate {
        val info = voucher.info
        val reasons = mutableListOf<String>()
        when (voucher.statusAt(now)) {
            VoucherStatus.EXPIRED -> reasons += "Voucher đã hết hạn"
            VoucherStatus.UPCOMING -> reasons += "Chưa tới giờ phát hành (${formatDateTime(info.startAt!!)})"
            VoucherStatus.UNAVAILABLE -> reasons += "Nguồn báo không còn khả dụng"
            VoucherStatus.ACTIVE, VoucherStatus.UNVERIFIED -> Unit
        }
        if (info.minOrder != null && order.orderValue < info.minOrder) {
            reasons += "Thiếu ${formatMoney(info.minOrder - order.orderValue)} để đạt đơn tối thiểu ${formatMoney(info.minOrder)}"
        }
        if (info.industry != null && order.industry != null && fold(info.industry) != fold(order.industry)) {
            reasons += "Chỉ áp dụng cho ngành hàng ${info.industry}"
        }
        if (reasons.isNotEmpty()) return Estimate.NotEligible(reasons)

        val notes = buildList {
            if (info.minOrder == null) add("Nguồn không nêu đơn tối thiểu")
            if (info.endAt == null) add("Nguồn không nêu hạn dùng")
            if (info.shopName != null) add("Chỉ áp dụng tại shop ${info.shopName}")
            if (info.industry != null && order.industry == null) add("Chỉ áp dụng ngành hàng ${info.industry}")
        }
        return when (info.discountType) {
            DiscountType.PERCENT, DiscountType.COIN_CASHBACK -> percentBased(info, order, notes)
            DiscountType.FIXED -> info.discountAmount
                ?.let { Estimate.Eligible(minOf(it, order.orderValue), isCoins = false, notes) }
                ?: Estimate.Unknown("Nguồn không nêu số tiền giảm")
            DiscountType.FREESHIP -> freeship(info, order, notes)
            DiscountType.OTHER -> Estimate.Unknown("Chưa rõ cách giảm giá")
        }
    }

    private fun percentBased(info: VoucherInfo, order: OrderInput, notes: List<String>): Estimate {
        val isCoins = info.discountType == DiscountType.COIN_CASHBACK
        val percent = info.discountPercent
        if (percent == null) {
            val fixed = info.discountAmount ?: return Estimate.Unknown("Nguồn không nêu tỷ lệ giảm")
            return Estimate.Eligible(fixed, isCoins, notes)
        }
        val raw = (order.orderValue * percent / 100).toLong()
        val capNote = if (info.maxDiscount == null) listOf("Nguồn không nêu mức giảm tối đa") else emptyList()
        return Estimate.Eligible(minOf(raw, info.maxDiscount ?: raw), isCoins, notes + capNote)
    }

    /** Freeship chỉ giảm trên phí vận chuyển, không phụ thuộc giá trị hàng. */
    private fun freeship(info: VoucherInfo, order: OrderInput, notes: List<String>): Estimate {
        val fee = order.shippingFee ?: return Estimate.Unknown("Nhập phí vận chuyển để tính voucher Freeship")
        val byPercent = info.discountPercent?.let { (fee * it / 100).toLong() } ?: fee
        val cap = info.maxDiscount ?: info.discountAmount
        val capNote = if (cap == null) listOf("Nguồn không nêu mức giảm tối đa") else emptyList()
        return Estimate.Eligible(minOf(byPercent, cap ?: byPercent), isCoins = false, notes + capNote)
    }
}

data class RankedVoucher(val item: VoucherItem, val estimate: Estimate)

data class Ranking(
    /** Dùng được, tiết kiệm nhiều nhất đứng đầu. Voucher hoàn Xu xếp sau voucher giảm tiền. */
    val eligible: List<RankedVoucher>,
    val notEligible: List<RankedVoucher>,
    val unknown: List<RankedVoucher>,
) {
    val best: RankedVoucher? get() = eligible.firstOrNull { (it.estimate as Estimate.Eligible).amount > 0 }
}

object VoucherRanker {
    fun rank(items: List<VoucherItem>, order: OrderInput, now: Long): Ranking {
        val all = items.map { RankedVoucher(it, DiscountCalculator.estimate(it.voucher, order, now)) }
        val eligible = all.filter { it.estimate is Estimate.Eligible }.sortedWith(
            compareBy<RankedVoucher> { (it.estimate as Estimate.Eligible).isCoins }
                .thenByDescending { (it.estimate as Estimate.Eligible).amount }
                .thenBy { it.item.voucher.info.endAt ?: Long.MAX_VALUE }
        )
        // Voucher chỉ thiếu một ít giá trị đơn hàng hữu ích hơn, nên xếp trước.
        val notEligible = all.filter { it.estimate is Estimate.NotEligible }.sortedWith(
            compareBy<RankedVoucher> { (it.estimate as Estimate.NotEligible).reasons.size }
                .thenBy { it.item.voucher.info.minOrder ?: 0L }
        )
        return Ranking(eligible, notEligible, all.filter { it.estimate is Estimate.Unknown })
    }
}
