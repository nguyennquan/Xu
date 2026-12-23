package vn.nguyennquan.shopeevoucherhub.domain

import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime

/** Bản nháp đọc được từ dữ liệu người dùng đưa vào. Người dùng luôn xem lại [warnings] trước khi lưu. */
data class VoucherDraft(val info: VoucherInfo, val warnings: List<String> = emptyList())

/**
 * Đọc voucher từ văn bản tự do (dán từ clipboard hoặc chia sẻ từ app khác).
 * Chỉ lấy những gì có trong văn bản; thiếu hoặc mơ hồ thì để trống và cảnh báo.
 */
object VoucherTextParser {
    private const val MAX_TEXT = 100_000
    private const val M = MONEY_PATTERN

    private val PERCENT = Regex("(\\d{1,3}(?:[.,]\\d)?)\\s*%")
    private val CAP = Regex("(?:toi da|max)\\s*:?\\s*($M)")
    private val MIN_ORDER = Regex(
        "(?:don hang toi thieu|don toi thieu|don hang tu|don tu|don hang|don|toi thieu|min)\\s*(?:tu|>=|≥|:)?\\s*($M)"
    )
    private val FIXED = Regex("(?:giam|tru|voucher|ma)\\s*(?:ngay|truc tiep|them|gia|den)?\\s*($M)")
    private val COIN_AMOUNT = Regex("hoan\\s*(?:den|ngay)?\\s*($M)")
    private val SHIPPING = Regex("free\\s?ship|mien phi (?:van chuyen|giao hang)|phi (?:van chuyen|ship)|ma van chuyen")
    private val SHIPPING_AMOUNT = Regex("(?:free\\s?ship|van chuyen|phi ship)\\s*(?:xtra)?\\s*($M)")
    private val COINS = Regex("hoan[^\\n]{0,40}\\bxu\\b")
    private val CODE_LABEL = Regex("(?:nhap ma|ma giam gia|ma voucher|ma|code|nhap)\\s*[:\\-]?\\s*[\"“'\\[]?\\s*")
    private val CODE = Regex("[A-Z0-9]{4,20}(?![A-Za-z0-9])")
    private val MONEY_LIKE = Regex("\\d+(K|TR|VND|D)?|\\d+TR\\d")
    private val NOT_CODES = setOf(
        "FREESHIP", "SHOPEE", "VOUCHER", "XTRA", "EXTRA", "LIVE", "SALE", "FLASH", "FLASHSALE", "HOAN", "GIAM", "MALL", "HSD", "CODE",
    )
    private val SHOP = Regex("(?:shop|cua hang)\\s*:\\s*([^\\n,;|]{2,60})")
    private val INDUSTRY = Regex("nganh hang\\s*:\\s*([^\\n,;|]{2,60})")
    private val BANKS = Regex(
        "\\b(?:ngan hang|vietcombank|vcb|bidv|vietinbank|techcombank|mb ?bank|vpbank|tpbank|sacombank|acb|visa|mastercard|jcb|the tin dung|shopeepay)\\b"
    )

    private const val TIME = "(?:(\\d{1,2})\\s*(?:h|:|g)\\s*(\\d{2})?)"
    private const val DAY = "(\\d{1,2})(?:/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?|[-.](\\d{1,2})[-.](\\d{4}))(?![\\d/])"
    private val SAME_DAY_RANGE = Regex("$TIME\\s*(?:-|–|~|den|toi)\\s*$TIME\\s*(?:cung ngay|ngay|,)?\\s*$DAY")
    private val MOMENT = Regex("(?:$TIME\\s*(?:ngay|,|-|–)?\\s*)?(?<!\\d)$DAY(?:\\s+(?:luc\\s*)?$TIME)?")
    private val END_WORD = Regex("(?:hsd|han dung|han su dung|het han|han|den|toi|ket thuc|truoc|het)[^\\d\\n]{0,15}$")
    private val START_WORD = Regex("(?:tu|bat dau|mo|phat hanh|luc|tung)[^\\d\\n]{0,15}$")

    /** Tách văn bản thành nhiều voucher rồi đọc từng phần. [today] dùng để suy ra năm khi văn bản chỉ ghi ngày/tháng. */
    fun parse(text: String, today: LocalDate): List<VoucherDraft> =
        split(Normalizer.normalize(text.take(MAX_TEXT), Normalizer.Form.NFC).replace("\r", ""))
            .mapNotNull { parseOne(it, today) }

    /** Mỗi đoạn cách nhau dòng trống là một voucher. Trong một đoạn, nếu nhiều dòng đều có mã riêng thì mỗi dòng là một voucher. */
    private fun split(text: String): List<String> =
        text.split(Regex("\\n\\s*\\n")).flatMap { block ->
            val lines = block.lines().filter(String::isNotBlank)
            val withOffer = lines.count { findCode(it) != null && hasOffer(fold(it)) }
            if (withOffer >= 2) lines else listOf(lines.joinToString("\n"))
        }.filter(String::isNotBlank)

    private fun hasOffer(folded: String) =
        PERCENT.containsMatchIn(folded) || FIXED.containsMatchIn(folded) || SHIPPING.containsMatchIn(folded)

    private fun parseOne(block: String, today: LocalDate): VoucherDraft? {
        val warnings = mutableListOf<String>()
        val links = ShopeeLink.findIn(block)
        val link = links.firstOrNull(ShopeeLink::isValid)
        if (link == null && links.isNotEmpty()) warnings += "Bỏ qua link không thuộc Shopee Việt Nam"

        val body = ShopeeLink.stripFrom(block)
        val folded = fold(body)
        val code = findCode(body)
        if (code == null && link == null && !hasOffer(folded) && !COINS.containsMatchIn(folded)) return null

        val percent = PERCENT.find(folded)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 && it <= 100 }
        val cap = CAP.find(folded)?.money()
        val fixed = FIXED.findAll(folded).firstNotNullOfOrNull { it.money() }
        val shipping = SHIPPING.containsMatchIn(folded)
        val coins = COINS.containsMatchIn(folded)
        val type = when {
            coins -> DiscountType.COIN_CASHBACK
            shipping -> DiscountType.FREESHIP
            percent != null -> DiscountType.PERCENT
            fixed != null -> DiscountType.FIXED
            else -> DiscountType.OTHER
        }
        val amount = when (type) {
            DiscountType.FIXED -> fixed
            DiscountType.COIN_CASHBACK -> if (percent == null) COIN_AMOUNT.find(folded)?.money() else null
            else -> null
        }
        val maxDiscount = when (type) {
            DiscountType.FREESHIP -> cap ?: SHIPPING_AMOUNT.find(folded)?.money() ?: fixed
            DiscountType.PERCENT, DiscountType.COIN_CASHBACK -> cap
            else -> null
        }
        val minOrder = MIN_ORDER.findAll(folded).firstNotNullOfOrNull { it.money() }
        val period = findPeriod(folded, today, warnings)

        if (code == null) warnings += "Không tìm thấy mã voucher"
        if (type == DiscountType.OTHER) warnings += "Không đọc được mức giảm"
        if (type == DiscountType.PERCENT && cap == null) warnings += "Không thấy mức giảm tối đa"
        if (minOrder == null) warnings += "Không thấy đơn tối thiểu"
        if (period.second == null) warnings += "Không thấy hạn sử dụng"

        return VoucherDraft(
            VoucherInfo(
                title = titleOf(body, code),
                code = code,
                category = categoryOf(folded, shipping),
                discountType = type,
                discountPercent = percent,
                discountAmount = amount,
                maxDiscount = maxDiscount,
                minOrder = minOrder,
                startAt = period.first,
                endAt = period.second,
                conditions = body.trim().takeIf { it.lines().size > 1 || it.length > 120 }?.take(2000),
                industry = original(body, INDUSTRY.find(folded)),
                shopName = original(body, SHOP.find(folded)),
                link = link,
            ),
            warnings,
        )
    }

    private fun MatchResult.money(): Long? = parseMoney(groupValues[1])

    /** [fold] giữ nguyên vị trí ký tự nên lấy lại được đoạn văn bản gốc còn dấu. */
    private fun original(body: String, match: MatchResult?): String? =
        match?.groups?.get(1)?.range?.let { body.substring(it).trim().ifEmpty { null } }

    private fun findCode(body: String): String? {
        val text = ShopeeLink.stripFrom(body)
        val folded = fold(text)
        for (label in CODE_LABEL.findAll(folded)) {
            val previous = folded.getOrNull(label.range.first - 1)
            if (previous != null && previous.isLetterOrDigit()) continue
            CODE.matchAt(text, label.range.last + 1)?.value?.takeIf(::looksLikeCode)?.let { return it }
        }
        return Regex("(?<![A-Za-z0-9])[A-Z0-9]{5,20}(?![A-Za-z0-9])").findAll(text)
            .map { it.value }
            .firstOrNull { token -> looksLikeCode(token) && (token.any(Char::isDigit) || token.length >= 6) && !isPartOfVietnameseCaps(text, token) }
    }

    private fun looksLikeCode(token: String) =
        token.any(Char::isLetter) && token !in NOT_CODES && !MONEY_LIKE.matches(token)

    /** "KHUYENMAI" đứng giữa một dòng viết hoa toàn bộ thường là tiêu đề, không phải mã. */
    private fun isPartOfVietnameseCaps(text: String, token: String): Boolean {
        if (token.any(Char::isDigit)) return false
        val line = text.lines().firstOrNull { token in it } ?: return false
        return line.trim() != token && line.none(Char::isLowerCase)
    }

    private fun categoryOf(folded: String, shipping: Boolean): VoucherCategory = when {
        shipping && "xtra" in folded -> VoucherCategory.FREESHIP_XTRA
        shipping -> VoucherCategory.FREESHIP
        "shopee live" in folded || "livestream" in folded -> VoucherCategory.LIVE
        BANKS.containsMatchIn(folded) -> VoucherCategory.BANK
        "toan san" in folded -> VoucherCategory.PLATFORM
        "nganh hang" in folded -> VoucherCategory.INDUSTRY
        "thuong hieu" in folded || "shopee mall" in folded -> VoucherCategory.BRAND
        SHOP.containsMatchIn(folded) || "voucher shop" in folded || "ma shop" in folded -> VoucherCategory.SHOP
        else -> VoucherCategory.SHOPEE
    }

    private fun titleOf(body: String, code: String?): String {
        val line = body.lines().map { it.trim().trim('-', '•', '*', '|', ' ') }.firstOrNull { it.length >= 4 && it != code }
        return withoutCodeAndExpiry(line ?: "Voucher $code", code).replace(Regex("\\s+"), " ").take(120)
    }

    /** Mã và hạn dùng đã có ô riêng nên bỏ khỏi cuối tên; giữ nguyên nếu phần còn lại quá ngắn để hiểu. */
    private fun withoutCodeAndExpiry(line: String, code: String?): String {
        val labels = listOfNotNull(
            code?.let { "(?:(?:nhap|dung|voi)\\s+)?(?:ma|code)(?:\\s+voucher)?\\s*:?\\s*" + Regex.escape(fold(it)) },
            "(?:hsd|(?:het )?han(?: (?:su )?dung)?)\\s*:?\\s*\\d",
        )
        val cut = Regex("[\\s.,;:(-]+(?:${labels.joinToString("|")})").find(fold(line)) ?: return line
        return line.take(cut.range.first).trim().takeIf { it.length >= 8 } ?: line
    }

    private fun findPeriod(folded: String, today: LocalDate, warnings: MutableList<String>): Pair<Long?, Long?> {
        SAME_DAY_RANGE.find(folded)?.let { match ->
            val g = match.groupValues
            val date = date(g, 5, today)
            val from = time(g[1], g[2])
            val to = time(g[3], g[4])
            if (date != null && from != null && to != null && from < to) {
                return date.atTime(from).toVnMillis() to date.atTime(to).toVnMillis()
            }
        }
        val moments = MOMENT.findAll(folded).mapNotNull { match ->
            val g = match.groupValues
            val date = date(g, 3, today) ?: return@mapNotNull null
            val time = time(g[1], g[2]) ?: time(g[8], g[9])
            Triple(match, date, time)
        }.take(2).toList()
        if (moments.isEmpty()) return null to null

        fun start(index: Int) = moments[index].let { (_, date, time) -> date.atTime(time ?: LocalTime.MIN).toVnMillis() }
        fun end(index: Int) = moments[index].let { (_, date, time) ->
            if (time == null) date.endOfDayVn() else date.atTime(time).toVnMillis()
        }
        if (moments.size == 2) {
            val from = start(0)
            val to = end(1)
            if (from < to) return from to to
            warnings += "Khoảng thời gian không hợp lệ, hãy nhập lại"
            return null to null
        }
        val before = folded.substring(0, moments[0].first.range.first)
        return when {
            END_WORD.containsMatchIn(before) -> null to end(0)
            START_WORD.containsMatchIn(before) -> start(0) to null
            else -> {
                warnings += "Có nhắc ngày ${formatDate(start(0))} nhưng không rõ là ngày bắt đầu hay hạn dùng"
                null to null
            }
        }
    }

    private fun date(g: List<String>, at: Int, today: LocalDate): LocalDate? {
        val day = g[at].toIntOrNull() ?: return null
        val month = (g[at + 1].ifEmpty { g[at + 3] }).toIntOrNull() ?: return null
        val yearText = g[at + 2].ifEmpty { g[at + 4] }
        fun of(year: Int) = runCatching { LocalDate.of(year, month, day) }.getOrNull()
        if (yearText.isNotEmpty()) return of(yearText.toInt().let { if (it < 100) 2000 + it else it })
        // Không ghi năm: chọn năm nay, trừ khi ngày đó đã qua hơn nửa năm (đăng cuối năm cho đầu năm sau).
        val thisYear = of(today.year) ?: return null
        return if (thisYear.isBefore(today.minusMonths(6))) of(today.year + 1) else thisYear
    }

    private fun time(hour: String, minute: String): LocalTime? {
        val h = hour.toIntOrNull() ?: return null
        val m = minute.toIntOrNull() ?: 0
        if (h == 24 && m == 0) return LocalTime.of(23, 59, 59)
        return if (h in 0..23 && m in 0..59) LocalTime.of(h, m) else null
    }
}
