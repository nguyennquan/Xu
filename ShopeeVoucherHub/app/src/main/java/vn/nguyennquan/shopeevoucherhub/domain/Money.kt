package vn.nguyennquan.shopeevoucherhub.domain

import java.text.Normalizer
import java.util.Locale

/** 1500000 -> "1.500.000đ" */
fun formatMoney(amount: Long): String = formatNumber(amount) + "đ"

fun formatNumber(amount: Long): String =
    "%,d".format(Locale.US, amount).replace(',', '.')

/** 100000 -> "100K", 1500000 -> "1,5TR". Số lẻ thì ghi đầy đủ để không làm tròn sai. */
fun formatShort(amount: Long): String = when {
    amount >= 1_000_000 && amount % 100_000 == 0L -> {
        val tenths = amount / 100_000
        if (tenths % 10 == 0L) "${tenths / 10}TR" else "${tenths / 10},${tenths % 10}TR"
    }
    amount >= 1_000 && amount % 1_000 == 0L -> "${amount / 1_000}K"
    else -> formatMoney(amount)
}

fun formatPercent(percent: Double): String =
    if (percent % 1.0 == 0.0) "${percent.toLong()}%" else "${percent.toString().replace('.', ',')}%"

private val MARKS = Regex("\\p{Mn}+")

/**
 * Bỏ dấu tiếng Việt và viết thường. Chuỗi được đưa về NFC trước nên mỗi ký tự vào cho đúng một ký tự ra;
 * nhờ vậy vị trí tìm thấy trong chuỗi bỏ dấu dùng được cho chuỗi NFC gốc.
 */
fun fold(text: String): String = buildString(text.length) {
    for (char in Normalizer.normalize(text, Normalizer.Form.NFC)) {
        val base = when (char) {
            'đ', 'Đ' -> 'd'
            else -> Normalizer.normalize(char.toString(), Normalizer.Form.NFD).replace(MARKS, "").firstOrNull() ?: ' '
        }
        append(base.lowercaseChar())
    }
}

internal const val MONEY_PATTERN =
    "(?:\\d{1,3}(?:[.,]\\d{3})+|\\d+(?:[.,]\\d+)?)\\s*(?:trieu|tr\\d?|nghin|ngan|k|vnd|dong|₫|d)?(?![a-z0-9%])"

private val MONEY_PARTS = Regex("(\\d[\\d.,]*)\\s*(trieu|tr(\\d)?|nghin|ngan|k|vnd|dong|₫|d)?")

/**
 * Đọc số tiền viết theo kiểu Việt Nam: "100k", "1tr5", "1,5 triệu", "500.000đ", "500000".
 * Số nhỏ hơn 1000 mà không có đơn vị là mơ hồ (99 đồng hay 99 nghìn?) nên trả về null, trừ số 0.
 */
fun parseMoney(raw: String): Long? {
    val match = MONEY_PARTS.matchEntire(fold(raw).trim()) ?: return null
    val number = match.groupValues[1]
    val unit = match.groupValues[2]
    val multiplier = when {
        unit.startsWith("tr") -> 1_000_000L
        unit == "k" || unit == "nghin" || unit == "ngan" -> 1_000L
        else -> 1L
    }
    val grouped = Regex("\\d{1,3}([.,]\\d{3})+").matches(number)
    val value = if (grouped) {
        number.filter(Char::isDigit).toBigDecimalOrNull()
    } else {
        number.replace(',', '.').toBigDecimalOrNull()
    } ?: return null
    val extra = match.groupValues[3].toLongOrNull()?.times(100_000L) ?: 0L
    val total = value.multiply(multiplier.toBigDecimal()).toLong() + extra
    return if (unit.isEmpty() && total in 1..999) null else total
}
