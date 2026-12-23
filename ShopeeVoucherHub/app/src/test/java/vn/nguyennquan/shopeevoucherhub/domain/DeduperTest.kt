package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DeduperTest {
    private val base = fixed("Giảm 50K", 50_000).copy(code = "ABC50")

    @Test fun `cung ma va thoi gian giao nhau la mot voucher`() =
        assertNotNull(VoucherDeduper(listOf(voucher(base))).find(base.copy(title = "Tên khác", code = "abc50 "), SourceId.FILE))

    @Test fun `cung ma o dot sale khac la voucher khac`() {
        val nextMonth = base.copy(startAt = NOW + 700 * HOUR, endAt = NOW + 710 * HOUR)
        assertNull(VoucherDeduper(listOf(voucher(base))).find(nextMonth, SourceId.MANUAL))
    }

    @Test fun `cung ma nhung khac shop la voucher khac`() =
        assertNull(VoucherDeduper(listOf(voucher(base.copy(shopName = "Shop A")))).find(base.copy(shopName = "Shop B"), SourceId.MANUAL))

    @Test fun `khong co ma thi so noi dung`() {
        val noCode = base.copy(code = null)
        val deduper = VoucherDeduper(listOf(voucher(noCode)))
        assertNotNull(deduper.find(noCode.copy(title = "giam 50k"), SourceId.FILE))
        assertNull(deduper.find(noCode.copy(discountAmount = 60_000), SourceId.FILE))
    }

    @Test fun `cung ID nguon la mot voucher du ma da doi`() {
        val known = voucher(base.copy(externalId = "x1"), source = SourceId.PUBLIC)
        val deduper = VoucherDeduper(listOf(known))
        assertNotNull(deduper.find(base.copy(code = "MOI", externalId = "x1"), SourceId.PUBLIC))
        assertNull(deduper.find(base.copy(externalId = "x2"), SourceId.PUBLIC))
    }

    private fun merge(old: Voucher, info: VoucherInfo, source: SourceId) =
        VoucherDeduper.merge(old, info, source, "moi", Verification.NONE, NOW + 1)

    @Test fun `nguon kem tin cay chi dien vao cho trong`() {
        val old = voucher(base.copy(minOrder = null), source = SourceId.OFFICIAL, verification = Verification.SOURCE)
        val merged = merge(old, base.copy(discountAmount = 99_000, minOrder = 10_000), SourceId.PUBLIC)
        assertEquals(50_000L, merged.info.discountAmount)
        assertEquals(10_000L, merged.info.minOrder)
        assertEquals(SourceId.OFFICIAL, merged.source)
        assertEquals(Verification.SOURCE, merged.verification)
    }

    @Test fun `nguon dang tin hon duoc ghi de nhung khong xoa du lieu`() {
        val merged = merge(voucher(base, source = SourceId.PUBLIC), base.copy(discountAmount = 60_000, code = null), SourceId.OFFICIAL)
        assertEquals(60_000L, merged.info.discountAmount)
        assertEquals("ABC50", merged.info.code)
        assertEquals(SourceId.OFFICIAL, merged.source)
    }

    @Test fun `khong co gi moi thi giu nguyen thoi diem cap nhat`() {
        val old = Voucher("1", base, SourceId.FILE, "moi", Verification.NONE, NOW, NOW)
        assertSame(old, merge(old, base, SourceId.FILE))
    }
}
