package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarAndNoticeTest {
    @Test fun `lich du du 12 ngay sale doi va deu la du kien`() {
        val events = SaleCalendar.generate(LocalDate.of(2027, 1, 1), 12)
        val doubles = events.filter { it.kind == SaleKind.DOUBLE_DAY }.map { it.startAt.toVnDate() }
        assertEquals((1..12).map { LocalDate.of(2027, it, it) }, doubles)
        assertTrue(events.all { it.estimated })
        assertEquals(events.size, events.map { it.id }.toSet().size)
        assertTrue(events.any { "Sinh nhật" in it.name && it.startAt.toVnDate() == LocalDate.of(2027, 12, 12) })
    }

    @Test fun `black friday la thu sau sau le ta on`() {
        assertEquals(LocalDate.of(2026, 11, 27), SaleCalendar.blackFriday(2026))
        assertEquals(LocalDate.of(2024, 11, 29), SaleCalendar.blackFriday(2024))
    }

    @Test fun `dot sale da qua khong nam trong lich`() =
        assertFalse(SaleCalendar.generate(LocalDate.of(2026, 12, 13), 1).any { it.kind == SaleKind.DOUBLE_DAY })

    private val saved = WalletState(NOW)
    private val prefs = NoticePrefs(expiringLeadHours = 12)

    @Test fun `nhac truoc gio mo 15 phut va chi mot lan`() {
        val start = NOW + HOUR
        val plan = NoticePlanner.plan(listOf(item(fixed("a", 1).copy(startAt = start, endAt = start + HOUR))), emptyList(), prefs, NOW)
        assertEquals(start - 15 * 60_000, NoticePlanner.nextFireAt(plan, NOW))
        assertTrue(NoticePlanner.due(plan, emptySet(), NOW).isEmpty())
        val due = NoticePlanner.due(plan, emptySet(), start - 60_000)
        assertEquals(NoticeGroup.UPCOMING, due.single().group)
        assertTrue(NoticePlanner.due(plan, setOf(due.single().key), start - 60_000).isEmpty())
        assertTrue("không nhắc khi đã qua giờ mở", NoticePlanner.due(plan, emptySet(), start).isEmpty())
    }

    @Test fun `chi nhac het han voi voucher trong vi va chua dung`() {
        val info = fixed("a", 1).copy(endAt = NOW + HOUR)
        fun count(wallet: WalletState?) = NoticePlanner.plan(listOf(item(info, wallet)), emptyList(), prefs, NOW).size
        assertEquals(0, count(null))
        assertEquals(1, count(saved))
        assertEquals(0, count(saved.copy(usedAt = NOW)))
    }

    @Test fun `tat nhom nao thi khong nhac nhom do`() {
        val events = listOf(SaleEvent("e", "Sale", SaleKind.SPECIAL, NOW + HOUR, NOW + 2 * HOUR, false))
        assertEquals(1, NoticePlanner.plan(emptyList(), events, prefs, NOW).size)
        assertEquals(0, NoticePlanner.plan(emptyList(), events, prefs.copy(enabled = setOf(NoticeGroup.NEW)), NOW).size)
    }

    @Test fun `sau dong bo bao voucher moi va muc giam tot`() {
        val added = listOf(voucher(fixed("nho", 10_000)), voucher(fixed("lon", 200_000)), voucher(fixed("het", 900_000).copy(endAt = NOW - 1)))
        val notices = NoticePlanner.afterSync(added, prefs, NOW)
        assertEquals(listOf(NoticeGroup.NEW, NoticeGroup.BIG_DISCOUNT), notices.map { it.group })
        assertEquals("Có 2 voucher mới", notices[0].title)
        assertEquals("lon", notices[1].text)
        assertTrue(NoticePlanner.afterSync(emptyList(), prefs, NOW).isEmpty())
    }

    @Test fun `dem nguoc va tien`() {
        assertEquals("01:01:01", formatCountdown(3_661_000))
        assertEquals("2 ngày 00:00:05", formatCountdown(2 * 24 * HOUR + 5_000))
        assertEquals("00:00:00", formatCountdown(-5))
        assertEquals("1,5TR", formatShort(1_500_000))
        assertEquals("99K", formatShort(99_000))
        assertEquals("1.234.567đ", formatMoney(1_234_567))
    }
}
