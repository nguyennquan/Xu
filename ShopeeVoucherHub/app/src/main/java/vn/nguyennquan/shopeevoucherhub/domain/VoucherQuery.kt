package vn.nguyennquan.shopeevoucherhub.domain

enum class VoucherSort(val label: String) {
    NEWEST("Mới cập nhật"),
    ENDING_SOON("Sắp hết hạn"),
    STARTING_SOON("Sắp phát hành"),
    DISCOUNT_HIGH("Giảm nhiều nhất"),
    MIN_ORDER_LOW("Đơn tối thiểu thấp"),
}

data class VoucherQuery(
    val text: String = "",
    val categories: Set<VoucherCategory> = emptySet(),
    val industry: String? = null,
    val statuses: Set<VoucherStatus> = emptySet(),
    /** Giữ voucher có mức giảm tối đa đã biết từ giá trị này trở lên. */
    val minDiscount: Long? = null,
    /** Giữ voucher có đơn tối thiểu không vượt quá giá trị này. */
    val maxMinOrder: Long? = null,
    val sort: VoucherSort = VoucherSort.NEWEST,
) {
    val activeFilterCount: Int
        get() = categories.size + statuses.size +
            listOf(industry, minDiscount, maxMinOrder).count { it != null }

    fun apply(items: List<VoucherItem>, now: Long): List<VoucherItem> {
        val words = fold(text).split(' ').filter(String::isNotBlank)
        return items.filter { matches(it.voucher, words, now) }.sortedWith(comparator(now))
    }

    private fun matches(voucher: Voucher, words: List<String>, now: Long): Boolean {
        val info = voucher.info
        if (categories.isNotEmpty() && info.category !in categories) return false
        if (statuses.isNotEmpty() && voucher.statusAt(now) !in statuses) return false
        if (industry != null && fold(info.industry.orEmpty()) != fold(industry)) return false
        if (minDiscount != null && (info.maxPotential ?: 0L) < minDiscount) return false
        // Không rõ đơn tối thiểu thì không thể khẳng định voucher phù hợp, nên loại ra.
        if (maxMinOrder != null && (info.minOrder == null || info.minOrder > maxMinOrder)) return false
        if (words.isEmpty()) return true
        val haystack = fold(
            listOfNotNull(info.title, info.code, info.shopName, info.industry, info.conditions, info.category.label)
                .joinToString(" ")
        )
        return words.all { it in haystack }
    }

    private fun comparator(now: Long): Comparator<VoucherItem> = when (sort) {
        VoucherSort.NEWEST -> compareByDescending { it.voucher.updatedAt }
        VoucherSort.ENDING_SOON -> compareBy { item ->
            item.voucher.info.endAt?.takeIf { it > now } ?: Long.MAX_VALUE
        }
        VoucherSort.STARTING_SOON -> compareBy { item ->
            item.voucher.info.startAt?.takeIf { it > now } ?: Long.MAX_VALUE
        }
        VoucherSort.DISCOUNT_HIGH -> compareByDescending<VoucherItem> { it.voucher.info.maxPotential ?: -1L }
            .thenByDescending { it.voucher.info.discountPercent ?: 0.0 }
        VoucherSort.MIN_ORDER_LOW -> compareBy { it.voucher.info.minOrder ?: Long.MAX_VALUE }
    }
}
