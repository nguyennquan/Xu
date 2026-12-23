package vn.nguyennquan.shopeevoucherhub.domain

/**
 * Nhận ra voucher trùng nhau. Hai bản ghi là một khi:
 * 1. cùng nguồn và cùng ID do nguồn cấp; hoặc
 * 2. cùng mã, cùng shop và khoảng thời gian có giao nhau (cùng mã ở đợt sale khác là voucher khác); hoặc
 * 3. không có mã, nhưng tên, mức giảm, đơn tối thiểu và thời hạn đều giống nhau.
 */
class VoucherDeduper(existing: Collection<Voucher>) {
    private val byExternalId = HashMap<String, Voucher>()
    private val byContent = HashMap<String, MutableList<Voucher>>()

    init {
        existing.forEach(::add)
    }

    fun add(voucher: Voucher) {
        voucher.info.externalId?.let { byExternalId["${voucher.source}|$it"] = voucher }
        byContent.getOrPut(contentKey(voucher.info)) { mutableListOf() }.let { bucket ->
            bucket.removeAll { it.id == voucher.id }
            bucket += voucher
        }
    }

    fun find(info: VoucherInfo, source: SourceId): Voucher? {
        info.externalId?.let { id -> byExternalId["$source|$id"]?.let { return it } }
        return byContent[contentKey(info)]?.firstOrNull { known ->
            // Cùng nguồn mà ID nguồn khác nhau thì chính nguồn đã coi đó là hai voucher.
            val conflictingIds = known.source == source && info.externalId != null &&
                known.info.externalId != null && known.info.externalId != info.externalId
            !conflictingIds && overlaps(known.info, info)
        }
    }

    private fun contentKey(info: VoucherInfo): String {
        val shop = fold(info.shopName.orEmpty()).trim()
        val code = info.code?.trim()?.uppercase()
        if (!code.isNullOrEmpty()) return "code|$code|$shop"
        return listOf(
            "text", fold(info.title).trim(), shop, info.discountType, info.discountPercent, info.discountAmount,
            info.maxDiscount, info.minOrder, info.startAt, info.endAt,
        ).joinToString("|")
    }

    private fun overlaps(a: VoucherInfo, b: VoucherInfo): Boolean =
        (a.startAt ?: Long.MIN_VALUE) <= (b.endAt ?: Long.MAX_VALUE) &&
            (b.startAt ?: Long.MIN_VALUE) <= (a.endAt ?: Long.MAX_VALUE)

    companion object {
        /**
         * Gộp dữ liệu mới vào bản ghi cũ. Nguồn đáng tin hơn hoặc ngang bằng được ghi đè;
         * nguồn kém tin cậy hơn chỉ được điền vào chỗ còn trống. Trường null không bao giờ xóa dữ liệu đã có.
         */
        fun merge(
            old: Voucher,
            info: VoucherInfo,
            source: SourceId,
            sourceName: String,
            verification: Verification,
            now: Long,
        ): Voucher {
            val incomingWins = source.trust >= old.source.trust
            fun <T> pick(oldValue: T?, newValue: T?): T? =
                if (incomingWins) newValue ?: oldValue else oldValue ?: newValue

            val merged = VoucherInfo(
                title = if (incomingWins) info.title else old.info.title,
                code = pick(old.info.code, info.code),
                category = if (incomingWins) info.category else old.info.category,
                discountType = if (incomingWins && info.discountType != DiscountType.OTHER) info.discountType else old.info.discountType,
                discountPercent = pick(old.info.discountPercent, info.discountPercent),
                discountAmount = pick(old.info.discountAmount, info.discountAmount),
                maxDiscount = pick(old.info.maxDiscount, info.maxDiscount),
                minOrder = pick(old.info.minOrder, info.minOrder),
                startAt = pick(old.info.startAt, info.startAt),
                endAt = pick(old.info.endAt, info.endAt),
                conditions = pick(old.info.conditions, info.conditions),
                industry = pick(old.info.industry, info.industry),
                shopName = pick(old.info.shopName, info.shopName),
                link = pick(old.info.link, info.link),
                externalId = if (source == old.source) info.externalId ?: old.info.externalId
                else if (incomingWins) info.externalId else old.info.externalId,
                unavailable = if (incomingWins) info.unavailable else old.info.unavailable,
            )
            val candidate = old.copy(
                info = merged,
                source = if (incomingWins) source else old.source,
                sourceName = if (incomingWins) sourceName else old.sourceName,
                verification = minOf(old.verification, verification),
            )
            return if (candidate == old) old else candidate.copy(updatedAt = now)
        }
    }
}
