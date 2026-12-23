package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TextParserTest {
    private fun parse(text: String) = VoucherTextParser.parse(text, LocalDate.of(2026, 12, 10))
    private fun one(text: String) = parse(text).single().info

    @Test fun `tien viet kieu Viet Nam`() {
        mapOf(
            "100k" to 100_000L, "1tr5" to 1_500_000L, "1,5 triệu" to 1_500_000L, "500.000đ" to 500_000L, "500000" to 500_000L,
            "20 nghìn" to 20_000L, "0đ" to 0L, "0" to 0L, "2tr" to 2_000_000L, "1.200.000" to 1_200_000L,
        ).forEach { (text, value) -> assertEquals(text, value, parseMoney(text)) }
        listOf("99", "abc", "", "k", "-5k").forEach { assertNull(it, parseMoney(it)) }
    }

    @Test fun `phan tram day du thong tin`() {
        val info = one("Giảm 15% tối đa 100K cho đơn từ 500K. Nhập mã SALE1212. HSD: 23:59 12/12/2026")
        assertEquals(DiscountType.PERCENT, info.discountType)
        assertEquals(15.0, info.discountPercent!!, 0.0)
        assertEquals(100_000L, info.maxDiscount)
        assertEquals(500_000L, info.minOrder)
        assertEquals("SALE1212", info.code)
        assertEquals(at("2026-12-12T23:59:00"), info.endAt)
        assertNull(info.startAt)
    }

    @Test fun `ten khong lap lai ma va han dung`() {
        assertEquals("Giảm 15% tối đa 100K cho đơn từ 500K", one("Giảm 15% tối đa 100K cho đơn từ 500K. Nhập mã SALE1212. HSD: 23:59 12/12/2026").title)
        assertEquals("Freeship đơn từ 99K", one("Freeship đơn từ 99K hạn 31/12/2026").title)
        assertEquals("Mã SALE1212 giảm 50K", one("Mã SALE1212 giảm 50K").title)
    }

    @Test fun `giam tien truc tiep`() {
        val info = one("Voucher giảm 50k đơn tối thiểu 299k mã: HELLO50")
        assertEquals(DiscountType.FIXED, info.discountType)
        assertEquals(50_000L, info.discountAmount)
        assertEquals(299_000L, info.minOrder)
        assertEquals("HELLO50", info.code)
    }

    @Test fun `freeship xtra`() {
        val info = one("Freeship Xtra tối đa 25K đơn từ 0đ, mã SHIPX25")
        assertEquals(VoucherCategory.FREESHIP_XTRA, info.category)
        assertEquals(DiscountType.FREESHIP, info.discountType)
        assertEquals(25_000L, info.maxDiscount)
        assertEquals(0L, info.minOrder)
        assertEquals("SHIPX25", info.code)
    }

    @Test fun `hoan xu va ngan hang`() {
        val coins = one("Hoàn 10% tối đa 50K Shopee Xu đơn từ 200K mã XU50K1")
        assertEquals(DiscountType.COIN_CASHBACK, coins.discountType)
        assertEquals(50_000L, coins.maxDiscount)
        assertEquals(VoucherCategory.BANK, one("Giảm 100K đơn từ 1tr5 thẻ tín dụng Vietcombank mã VCB100").category)
    }

    @Test fun `gio mo va khoang thoi gian`() {
        assertEquals(at("2026-12-12T00:00:00"), one("Mở lúc 0h ngày 12/12: giảm 100K đơn từ 1tr mã MO0H").startAt)
        val range = one("Giảm 20% từ 10/12 đến 15/12 mã TUAN20")
        assertEquals(at("2026-12-10T00:00:00"), range.startAt)
        assertEquals(at("2026-12-15T23:59:59"), range.endAt)
        val sameDay = one("Giảm 20K khung giờ 12h - 14h ngày 12/12 mã TRUA20")
        assertEquals(at("2026-12-12T12:00:00"), sameDay.startAt)
        assertEquals(at("2026-12-12T14:00:00"), sameDay.endAt)
    }

    @Test fun `ngay dau nam sau duoc hieu dung nam`() =
        assertEquals(at("2027-01-01T23:59:59"), one("Giảm 10K mã NAMMOI1 hạn dùng 1/1").endAt)

    @Test fun `ngay mo ho thi canh bao, khong doan`() {
        val draft = parse("Giảm 10K mã LEEEE1 12/12").single()
        assertNull(draft.info.startAt)
        assertNull(draft.info.endAt)
        assertTrue(draft.warnings.any { "không rõ" in it })
    }

    @Test fun `nhieu voucher trong mot van ban`() {
        val codes = parse("Giảm 10K mã AAAA10\nGiảm 20K mã BBBB20\n\nFreeship 15K mã CCCC15").map { it.info.code }
        assertEquals(listOf("AAAA10", "BBBB20", "CCCC15"), codes)
    }

    @Test fun `chi giu link Shopee`() {
        assertEquals("https://shopee.vn/m/sale-12-12", one("Giảm 10K https://shopee.vn/m/sale-12-12.").link)
        val fake = parse("Giảm 10K mã FAKE10 https://shopee.vn.evil.com/login").single()
        assertNull(fake.info.link)
        assertTrue(fake.warnings.any { "link" in it })
    }

    @Test fun `van ban khong co voucher`() {
        assertTrue(parse("Chào bạn, mai đi cà phê không?").isEmpty())
        assertTrue(parse("").isEmpty())
    }

    @Test fun `ma khong bi nham voi so tien hay tu thuong gap`() {
        assertNull(one("GIẢM 100K FREESHIP").code)
        assertNull(one("Voucher giảm 50% toàn sàn SHOPEE").code)
    }

    @Test fun `van ban dai khong lam treo app`() {
        val start = System.nanoTime()
        parse("giam 10k ma ".repeat(9_000))
        parse("1".repeat(100_000))
        assertTrue("quá chậm", System.nanoTime() - start < 5_000_000_000)
    }
}
