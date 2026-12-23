package vn.nguyennquan.shopeevoucherhub.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

enum class SaleKind(val label: String) {
    DOUBLE_DAY("Ngày sale đôi"),
    MID_MONTH("Sale giữa tháng"),
    END_MONTH("Sale cuối tháng"),
    FLASH_SALE("Flash Sale"),
    SEASONAL("Siêu sale theo mùa"),
    BIRTHDAY("Sinh nhật Shopee"),
    BLACK_FRIDAY("Black Friday"),
    SPECIAL("Chiến dịch đặc biệt"),
}

data class SaleEvent(
    val id: String,
    val name: String,
    val kind: SaleKind,
    val startAt: Long,
    val endAt: Long,
    /** true: suy ra từ quy luật ngày hằng năm, chưa phải lịch Shopee công bố. */
    val estimated: Boolean,
)

/** Tạo lịch sale dự kiến theo quy luật ngày. Flash Sale, sale theo mùa và chiến dịch riêng do người dùng thêm. */
object SaleCalendar {

    fun generate(from: LocalDate, months: Int): List<SaleEvent> =
        (0 until months).flatMap { month(YearMonth.from(from).plusMonths(it.toLong())) }
            .filter { it.endAt >= from.startOfDayVn() }
            .sortedBy { it.startAt }

    private fun month(ym: YearMonth): List<SaleEvent> = buildList {
        val m = ym.monthValue
        add(day(SaleKind.DOUBLE_DAY, if (m == 12) "Sale 12/12 – Sinh nhật Shopee" else "Sale $m/$m", ym.atDay(m)))
        add(day(SaleKind.MID_MONTH, "Sale giữa tháng $m", ym.atDay(15)))
        add(day(SaleKind.END_MONTH, "Sale cuối tháng $m", ym.atDay(25)))
        if (m == 11) add(day(SaleKind.BLACK_FRIDAY, "Black Friday", blackFriday(ym.year)))
    }

    /** Thứ Sáu ngay sau thứ Năm thứ tư của tháng 11. */
    fun blackFriday(year: Int): LocalDate =
        LocalDate.of(year, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY)).plusDays(1)

    private fun day(kind: SaleKind, name: String, date: LocalDate) =
        SaleEvent("rule-$kind-$date", name, kind, date.startOfDayVn(), date.endOfDayVn(), estimated = true)
}

/** Voucher liên quan tới một đợt sale: thời hạn giao với khung giờ của đợt sale. Không rõ ngày thì không tính. */
fun VoucherInfo.overlaps(event: SaleEvent): Boolean {
    if (startAt == null && endAt == null) return false
    return (startAt ?: Long.MIN_VALUE) <= event.endAt && (endAt ?: Long.MAX_VALUE) >= event.startAt
}
