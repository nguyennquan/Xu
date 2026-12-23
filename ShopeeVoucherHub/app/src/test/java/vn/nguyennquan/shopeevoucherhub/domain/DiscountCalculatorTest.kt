package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscountCalculatorTest {
    private fun estimate(info: VoucherInfo, order: Long, ship: Long? = null, industry: String? = null) =
        DiscountCalculator.estimate(voucher(info), OrderInput(order, ship, industry), NOW)

    private fun amount(estimate: Estimate) = (estimate as Estimate.Eligible).amount

    @Test fun `giam theo phan tram`() = assertEquals(45_000L, amount(estimate(percent("a", 15.0, 100_000), 300_000)))

    @Test fun `phan tram bi chan boi muc giam toi da`() = assertEquals(100_000L, amount(estimate(percent("a", 15.0, 100_000), 2_000_000)))

    @Test fun `phan tram khong ro muc toi da thi co ghi chu`() {
        val result = estimate(percent("a", 10.0, null), 500_000) as Estimate.Eligible
        assertEquals(50_000L, result.amount)
        assertTrue(result.notes.any { "tối đa" in it })
    }

    @Test fun `giam tien co dinh`() = assertEquals(50_000L, amount(estimate(fixed("a", 50_000), 500_000)))

    @Test fun `khong giam qua gia tri don hang`() = assertEquals(30_000L, amount(estimate(fixed("a", 50_000), 30_000)))

    @Test fun `don toi thieu tinh ca dung bang nguong`() {
        val info = fixed("a", 50_000, min = 500_000)
        assertEquals(50_000L, amount(estimate(info, 500_000)))
        val result = estimate(info, 450_000) as Estimate.NotEligible
        assertTrue(result.reasons.single().contains("Thiếu 50.000đ"))
    }

    @Test fun `freeship tinh theo phi van chuyen`() {
        val info = fixed("ship", 0).copy(discountType = DiscountType.FREESHIP, discountAmount = null, maxDiscount = 25_000)
        assertEquals(18_000L, amount(estimate(info, 500_000, ship = 18_000)))
        assertEquals(25_000L, amount(estimate(info, 500_000, ship = 40_000)))
        assertTrue(estimate(info, 500_000) is Estimate.Unknown)
    }

    @Test fun `hoan xu khong duoc tinh la tien`() {
        val info = percent("xu", 10.0, 20_000).copy(discountType = DiscountType.COIN_CASHBACK)
        val result = estimate(info, 500_000) as Estimate.Eligible
        assertTrue(result.isCoins)
        assertEquals(20_000L, result.amount)
    }

    @Test fun `het han, chua mo va sai nganh hang deu khong du dieu kien`() {
        assertTrue(estimate(fixed("a", 1).copy(endAt = NOW), 100) is Estimate.NotEligible)
        assertTrue(estimate(fixed("a", 1).copy(startAt = NOW + 1), 100) is Estimate.NotEligible)
        assertTrue(estimate(fixed("a", 1).copy(industry = "Mẹ và Bé"), 100, industry = "Điện tử") is Estimate.NotEligible)
        assertTrue(estimate(fixed("a", 1).copy(industry = "Mẹ và Bé"), 100, industry = "me va be") is Estimate.Eligible)
    }

    @Test fun `thieu muc giam thi khong doan`() =
        assertTrue(estimate(fixed("a", 1).copy(discountAmount = null), 100_000) is Estimate.Unknown)

    @Test fun `xep hang tiet kiem nhieu nhat truoc, xu sau tien`() {
        val coins = percent("xu", 50.0, 500_000).copy(discountType = DiscountType.COIN_CASHBACK)
        val ranking = VoucherRanker.rank(
            listOf(item(fixed("nho", 20_000)), item(coins), item(percent("lon", 15.0, 100_000)), item(fixed("thieu", 90_000, min = 1_000_000))),
            OrderInput(500_000), NOW,
        )
        assertEquals(listOf("lon", "nho", "xu"), ranking.eligible.map { it.item.voucher.info.title })
        assertEquals("lon", ranking.best?.item?.voucher?.info?.title)
        assertEquals("thieu", ranking.notEligible.single().item.voucher.info.title)
    }

    @Test fun `khong co voucher phu hop thi khong co lua chon tot nhat`() =
        assertNull(VoucherRanker.rank(listOf(item(fixed("a", 1, min = 100))), OrderInput(50), NOW).best)
}
