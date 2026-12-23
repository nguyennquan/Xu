package vn.nguyennquan.shopeevoucherhub.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import vn.nguyennquan.shopeevoucherhub.data.local.AppDatabase
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceDisabledException
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceRepository
import vn.nguyennquan.shopeevoucherhub.data.repo.VoucherRepository
import vn.nguyennquan.shopeevoucherhub.data.source.AuthorizedPartnerSource
import vn.nguyennquan.shopeevoucherhub.data.source.FeedClient
import vn.nguyennquan.shopeevoucherhub.data.source.FetchResult
import vn.nguyennquan.shopeevoucherhub.data.source.FileImportSource
import vn.nguyennquan.shopeevoucherhub.data.source.ManualVoucherSource
import vn.nguyennquan.shopeevoucherhub.data.source.OfficialShopeeSource
import vn.nguyennquan.shopeevoucherhub.data.source.PublicPromotionSource
import vn.nguyennquan.shopeevoucherhub.domain.HOUR
import vn.nguyennquan.shopeevoucherhub.domain.NOW
import vn.nguyennquan.shopeevoucherhub.domain.SaleEvent
import vn.nguyennquan.shopeevoucherhub.domain.SaleKind
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.fixed

/** Kiểm tra Room thật (chạy trong JVM bằng Robolectric), repository và đồng bộ nguồn. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class RepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: VoucherRepository
    private lateinit var sources: SourceRepository
    private val server = MockWebServer()
    private var now = NOW

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.SeedCategories).build()
        repo = VoucherRepository(db) { now }
        val client = FeedClient(cacheDir = null, requireHttps = false)
        sources = SourceRepository(
            listOf(OfficialShopeeSource(client), AuthorizedPartnerSource(client), PublicPromotionSource(client), ManualVoucherSource(), FileImportSource()),
            db.system(), repo,
        ) { now }
    }

    @After fun tearDown() {
        db.close()
        server.close()
    }

    private suspend fun add(vararg infos: VoucherInfo, source: SourceId = SourceId.MANUAL, complete: Boolean = false) =
        repo.ingest(infos.toList(), source, "test", Verification.NONE, complete)

    @Test fun `bang danh muc duoc tao san`() = runBlocking {
        repo.allItems()
        assertEquals(VoucherCategory.entries.map { it.name }, db.vouchers().categories().map { it.id })
    }

    @Test fun `luu, doc lai va loai trung`() = runBlocking {
        val info = fixed("A", 50_000).copy(code = "AAA", conditions = "x", shopName = "Shop", link = "https://shopee.vn/a")
        assertEquals(1, add(info, info).added.size)
        assertEquals(info, repo.allItems().single().voucher.info)
        val again = add(info)
        assertEquals(0, again.added.size + again.updated)
        assertEquals(1, again.unchanged)
    }

    @Test fun `cap nhat voucher khong lam mat vi va ghi chu`() = runBlocking {
        val id = add(fixed("A", 50_000).copy(code = "AAA")).added.single().id
        repo.toggleFavorite(id)
        repo.setNote(id, "mua sữa")
        now += HOUR / 2
        assertEquals(1, add(fixed("A mới", 60_000).copy(code = "AAA")).updated)
        val item = repo.allItems().single()
        assertEquals("A mới", item.voucher.info.title)
        assertEquals("mua sữa", item.wallet?.note)
    }

    @Test fun `vi ca nhan`() = runBlocking {
        val id = add(fixed("A", 1)).added.single().id
        repo.toggleFavorite(id)
        assertNull("không tự đánh dấu đã lưu trên Shopee", repo.item(id).first()?.wallet?.savedOnShopeeAt)
        repo.setSavedOnShopee(id, true)
        repo.setUsed(id, true)
        assertNotNull(repo.item(id).first()?.wallet?.savedOnShopeeAt)
        assertNotNull(repo.item(id).first()?.wallet?.usedAt)
        repo.toggleFavorite(id)
        assertNull(repo.item(id).first()?.wallet)
        assertEquals(5, repo.history(id).first().size)
    }

    @Test fun `xoa voucher xoa ca du lieu vi, giu lich su`() = runBlocking {
        val id = add(fixed("A", 1)).added.single().id
        repo.toggleFavorite(id)
        repo.delete(id)
        assertTrue(repo.allItems().isEmpty())
        assertNull(db.wallet().get(id))
        assertEquals("Xóa", repo.history(id).first().first().action)
    }

    @Test fun `xoa voucher het han`() = runBlocking {
        val old = add(fixed("Cũ trong ví", 1).copy(endAt = NOW - 1), fixed("Cũ", 2).copy(endAt = NOW - 1), fixed("Còn", 3), VoucherInfo("Không hạn")).added
        repo.toggleFavorite(old.first { it.info.title == "Cũ trong ví" }.id)
        assertEquals(1, repo.deleteExpired(walletOnly = true))
        assertEquals(1, repo.deleteExpired(walletOnly = false))
        assertEquals(setOf("Còn", "Không hạn"), repo.allItems().map { it.voucher.info.title }.toSet())
    }

    @Test fun `sua tay ghi de ca truong bi xoa trong`() = runBlocking {
        val id = add(fixed("A", 1).copy(shopName = "Shop"), source = SourceId.FILE).added.single().id
        assertEquals(id, repo.saveManual(id, fixed("B", 2), Verification.USER))
        val voucher = repo.allItems().single().voucher
        assertNull(voucher.info.shopName)
        assertEquals(SourceId.MANUAL, voucher.source)
        assertEquals(Verification.USER, voucher.verification)
    }

    @Test fun `xoa du lieu mau khong dung toi voucher that`() = runBlocking {
        add(fixed("Thật", 1))
        add(fixed("Mẫu", 2), source = SourceId.DEMO)
        assertEquals(1, repo.deleteDemo())
        assertEquals("Thật", repo.allItems().single().voucher.info.title)
    }

    @Test fun `lich sale khong nhan doi va giu su kien tu them`() = runBlocking {
        repo.ensureCalendar()
        val count = repo.upcomingEvents().size
        repo.addEvent(SaleEvent("custom", "Flash", SaleKind.FLASH_SALE, NOW + 1, NOW + HOUR, false))
        repo.ensureCalendar()
        assertEquals(count + 1, repo.upcomingEvents().size)
        repo.deleteEvent("custom")
        repo.deleteEvent(repo.upcomingEvents().first().id) // lịch dự kiến không xóa được
        assertEquals(count, repo.upcomingEvents().size)
    }

    // ----- Nguồn dữ liệu -----

    private fun feed(body: String) = server.enqueue(MockResponse().setBody(body))
    private suspend fun enable(id: SourceId) {
        sources.setEnabled(id, true)
        sources.setUrl(id, server.url("/feed.json").toString())
    }

    @Test fun `mac dinh khong goi mang`() = runBlocking {
        assertFalse(sources.sync().attempted)
        sources.setEnabled(SourceId.OFFICIAL, true) // bật nhưng chưa có địa chỉ
        assertFalse(sources.sync().attempted)
        assertEquals(0, server.requestCount)
    }

    @Test fun `dong bo them, cap nhat va danh dau voucher bi go`() = runBlocking {
        enable(SourceId.PUBLIC)
        feed("""{"complete":true,"vouchers":[{"id":"1","title":"Một","discountAmount":10000},{"id":"2","title":"Hai","discountAmount":20000}]}""")
        assertEquals(2, sources.sync().added.size)
        assertTrue(repo.allItems().all { it.voucher.verification == Verification.NONE })
        feed("""{"complete":true,"vouchers":[{"id":"1","title":"Một","discountAmount":15000}]}""")
        assertEquals("một voucher đổi giá, một voucher bị gỡ", 2, sources.sync().updated)
        val byId = repo.allItems().associateBy { it.voucher.info.externalId }
        assertEquals(15_000L, byId["1"]?.voucher?.info?.discountAmount)
        assertEquals(true, byId["2"]?.voucher?.info?.unavailable)
        assertTrue(sources.logs.first().all { it.success })
    }

    @Test fun `mat mang hoac loi may chu van giu du lieu cu`() = runBlocking {
        add(fixed("Đã có", 1))
        enable(SourceId.PUBLIC)
        server.enqueue(MockResponse().setResponseCode(500))
        assertTrue(sources.sync().errors.single().contains("500"))
        feed("không phải json")
        assertEquals(1, sources.sync().errors.size)
        server.shutdown()
        assertTrue(sources.sync().errors.single().contains("Không kết nối được"))
        assertEquals("Đã có", repo.allItems().single().voucher.info.title)
        assertEquals(3, sources.logs.first().count { !it.success })
    }

    @Test fun `chi chap nhan https`() = runBlocking {
        val result = FeedClient(null).fetch(server.url("/").toString())
        assertTrue((result as FetchResult.Failure).message.contains("https"))
        assertEquals(0, server.requestCount)
    }

    @Test fun `nguon dang tat thi khong nhan du lieu`() {
        runBlocking { sources.setEnabled(SourceId.FILE, false) }
        assertThrows(SourceDisabledException::class.java) { runBlocking { sources.ingestLocal(SourceId.FILE, listOf(fixed("A", 1)), "a.csv") } }
        runBlocking { assertEquals(1, sources.ingestLocal(SourceId.MANUAL, listOf(fixed("A", 1)), "Dán").added.size) }
    }
}
