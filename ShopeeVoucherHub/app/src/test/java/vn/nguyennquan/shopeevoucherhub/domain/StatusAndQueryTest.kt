package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusAndQueryTest {
    private fun status(start: Long?, end: Long?, unavailable: Boolean = false) =
        voucher(VoucherInfo("a", startAt = start, endAt = end, unavailable = unavailable)).statusAt(NOW)

    @Test fun `trang thai theo thoi gian`() {
        assertEquals(VoucherStatus.UPCOMING, status(NOW + 1, NOW + 2))
        assertEquals(VoucherStatus.ACTIVE, status(NOW, NOW + 1)) // đúng giờ mở
        assertEquals(VoucherStatus.EXPIRED, status(NOW - 2, NOW)) // đúng giờ hết hạn
        assertEquals(VoucherStatus.UNVERIFIED, status(NOW - 1, null))
        assertEquals(VoucherStatus.UPCOMING, status(NOW + 1, null))
        assertEquals(VoucherStatus.UNAVAILABLE, status(NOW - 1, NOW + 1, unavailable = true))
    }

    private val items = listOf(
        item(fixed("Giảm giá Điện thoại", 50_000, min = 500_000).copy(code = "DT50", industry = "Điện tử", category = VoucherCategory.INDUSTRY), updatedAt = NOW - 3),
        item(percent("Toàn sàn", 10.0, 100_000, min = 99_000).copy(category = VoucherCategory.PLATFORM, endAt = NOW + 5), updatedAt = NOW - 2),
        item(VoucherInfo("Sắp mở", shopName = "Shop Hoa", startAt = NOW + 10, endAt = NOW + HOUR), updatedAt = NOW - 1),
        item(fixed("Đã hết", 200_000).copy(endAt = NOW - 1), updatedAt = NOW),
    )

    private fun titles(query: VoucherQuery) = query.apply(items, NOW).map { it.voucher.info.title }

    @Test fun `tim kiem khong phan biet dau va hoa thuong`() {
        assertEquals(listOf("Giảm giá Điện thoại"), titles(VoucherQuery("dien THOAI")))
        assertEquals(listOf("Giảm giá Điện thoại"), titles(VoucherQuery("dt50")))
        assertEquals(listOf("Sắp mở"), titles(VoucherQuery("shop hoa")))
        assertEquals(emptyList<String>(), titles(VoucherQuery("không có")))
    }

    @Test fun `loc theo trang thai, danh muc va nganh hang`() {
        assertEquals(listOf("Sắp mở"), titles(VoucherQuery(statuses = setOf(VoucherStatus.UPCOMING))))
        assertEquals(listOf("Toàn sàn"), titles(VoucherQuery(categories = setOf(VoucherCategory.PLATFORM))))
        assertEquals(listOf("Giảm giá Điện thoại"), titles(VoucherQuery(industry = "Điện tử")))
    }

    @Test fun `loc theo muc giam va don toi thieu`() {
        assertEquals(listOf("Đã hết", "Toàn sàn"), titles(VoucherQuery(minDiscount = 100_000)))
        // "Sắp mở" không nêu đơn tối thiểu nên không được coi là phù hợp.
        assertEquals(listOf("Đã hết", "Toàn sàn"), titles(VoucherQuery(maxMinOrder = 99_000)))
    }

    @Test fun `sap xep`() {
        assertEquals("Đã hết", titles(VoucherQuery(sort = VoucherSort.NEWEST)).first())
        assertEquals("Toàn sàn", titles(VoucherQuery(sort = VoucherSort.ENDING_SOON)).first())
        assertEquals("Sắp mở", titles(VoucherQuery(sort = VoucherSort.STARTING_SOON)).first())
        assertEquals(listOf("Đã hết", "Toàn sàn", "Giảm giá Điện thoại", "Sắp mở"), titles(VoucherQuery(sort = VoucherSort.DISCOUNT_HIGH)))
        assertEquals("Đã hết", titles(VoucherQuery(sort = VoucherSort.MIN_ORDER_LOW)).first())
    }
}
