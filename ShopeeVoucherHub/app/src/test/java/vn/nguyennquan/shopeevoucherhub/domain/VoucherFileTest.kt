package vn.nguyennquan.shopeevoucherhub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VoucherFileTest {
    private fun parse(text: String, name: String = "a.csv") = VoucherFile.parse(text.toByteArray(), name)

    @Test fun `csv dau phay co ngoac kep`() {
        val file = parse("\uFEFFtitle,code,discountPercent,maxDiscount,minOrder,endAt,conditions\r\n\"Giảm 10%, toàn sàn\",abc10,10%,50000,99k,12/12/2026 23:59,\"Dòng 1\nDòng \"\"2\"\"\"\r\n")
        val info = file.drafts.single().info
        assertEquals("Giảm 10%, toàn sàn", info.title)
        assertEquals("ABC10", info.code)
        assertEquals(DiscountType.PERCENT, info.discountType)
        assertEquals(50_000L, info.maxDiscount)
        assertEquals(99_000L, info.minOrder)
        assertEquals(at("2026-12-12T23:59:00"), info.endAt)
        assertEquals("Dòng 1\nDòng \"2\"", info.conditions)
        assertTrue(file.errors.isEmpty())
    }

    @Test fun `csv dau cham phay cua Excel tieng Viet`() =
        assertEquals(50_000L, parse("title;discountAmount\nGiảm 50K;50.000\n").drafts.single().info.discountAmount)

    @Test fun `dong loi khong lam hong ca file`() {
        val file = parse("title,discountPercent\nTốt,10\nXấu,500\n,\nTốt 2,20")
        assertEquals(listOf("Tốt", "Tốt 2"), file.drafts.map { it.info.title })
        assertEquals(1, file.errors.size)
        assertTrue(file.errors.single().startsWith("Dòng 3"))
    }

    @Test fun `json co boc va danh sach tran`() {
        val row = """{"id":"v1","title":"A","category":"FREESHIP","maxDiscount":25000,"startAt":"2026-12-12T00:00:00+07:00"}"""
        listOf("""{"version":1,"vouchers":[$row]}""", "[$row]").forEach { text ->
            val info = parse(text, "a.json").drafts.single().info
            assertEquals("v1", info.externalId)
            assertEquals(DiscountType.FREESHIP, info.discountType)
            assertEquals(at("2026-12-12T00:00:00"), info.startAt)
        }
        assertTrue(parse("""{"complete":true,"vouchers":[]}""").complete)
    }

    @Test fun `file sai bao loi ro rang`() {
        listOf("{hỏng" to "a.json", "{\"x\":1}" to "a.json", "cot1,cot2\n1,2" to "a.csv", "title\n\"chưa đóng" to "a.csv", "" to "a.csv").forEach { (text, name) ->
            assertThrows(text, VoucherFileException::class.java) { parse(text, name) }
        }
        assertThrows(VoucherFileException::class.java) { VoucherFile.parse(byteArrayOf(0xC3.toByte(), 0x28), "a.csv") }
        assertThrows(VoucherFileException::class.java) { VoucherFile.parse(ByteArray(VoucherFile.MAX_BYTES + 1), "a.csv") }
    }

    @Test fun `link la bi loai va co canh bao`() {
        val draft = parse("title,link\nA,http://shopee.vn/x\n").drafts.single()
        assertNull(draft.info.link)
        assertEquals(1, draft.warnings.size)
    }

    @Test fun `xuat roi nhap lai khong mat du lieu`() {
        val info = percent("Giảm \"15%\"", 15.0, 100_000).copy(
            code = "ABC", category = VoucherCategory.BANK, conditions = "x\ny", industry = "Mẹ và Bé", shopName = "Shop", link = "https://shopee.vn/a", externalId = "id-1",
        )
        assertEquals(info, parse(VoucherFile.toJson(listOf(voucher(info))), "a.json").drafts.single().info)
    }

    @Test fun `file mau trong tai lieu nhap duoc`() {
        mapOf("mau-nhap.csv" to 3, "mau-nhap.json" to 2).forEach { (name, count) ->
            val file = VoucherFile.parse(java.io.File("../samples/$name").readBytes(), name)
            assertEquals(name, emptyList<String>(), file.errors)
            assertEquals(name, count, file.drafts.size)
        }
    }

    @Test fun `link Shopee hop le`() {
        listOf("https://shopee.vn/", "https://s.shopee.vn/abc", "https://shp.ee/xyz").forEach { assertTrue(it, ShopeeLink.isValid(it)) }
        listOf("http://shopee.vn", "https://shopee.vn.evil.com", "https://evilshopee.vn", "https://shopee.vn@evil.com", "javascript:alert(1)", "").forEach {
            assertTrue(it, !ShopeeLink.isValid(it))
        }
    }
}
