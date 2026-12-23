package vn.nguyennquan.shopeevoucherhub.android

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.nguyennquan.shopeevoucherhub.MainActivity
import vn.nguyennquan.shopeevoucherhub.VoucherHubApp
import vn.nguyennquan.shopeevoucherhub.data.prefs.ThemeMode
import vn.nguyennquan.shopeevoucherhub.demo.DemoData
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.notify.ReminderWorker
import vn.nguyennquan.shopeevoucherhub.notify.Reminders
import java.io.File

/** Chạy app thật (Activity, Compose, Room, DataStore, WorkManager) trong JVM. Không có mạng trong các test này. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class AppFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: VoucherHubApp = ApplicationProvider.getApplicationContext()
    private val container get() = app.container!!
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After fun tearDown() {
        scenario?.close()
        container.db.close()
    }

    private fun launch(intent: Intent = Intent(app, MainActivity::class.java)) {
        scenario = ActivityScenario.launch(intent)
    }

    private fun waitFor(text: String) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun ingest(vararg infos: VoucherInfo) = runBlocking {
        container.vouchers.ingest(infos.toList(), SourceId.MANUAL, "Nhập tay", Verification.NONE).added
    }

    /** Lưu ảnh màn hình để xem lại khi chạy với -Pshots=<thư mục>. */
    private fun shot(name: String) {
        val dir = System.getProperty("shots")?.takeIf(String::isNotBlank) ?: return
        compose.waitForIdle()
        scenario!!.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir, "$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun `chia se van ban, xem lai, luu, tim kiem va luu vao vi`() {
        launch(Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Giảm 15% tối đa 100K đơn từ 500K mã SHARE15 hạn 31/12/2099"))
        waitFor("Lưu 1 voucher")
        compose.onNodeWithText("Mã SHARE15", substring = true).assertIsDisplayed()
        shot("import")
        compose.onNodeWithText("Lưu 1 voucher").performClick()
        waitFor("1 voucher trong máy")

        compose.onNodeWithText("Voucher").performClick()
        waitFor("1/1 voucher")
        compose.onNode(hasSetTextAction()).performTextInput("khong ton tai")
        waitFor("Không có voucher phù hợp")
        compose.onNodeWithText("Bỏ lọc").performClick()
        waitFor("1/1 voucher")
        compose.onNodeWithContentDescription("Lưu vào ví").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("SHARE15", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ví voucher").performClick()
        waitFor("Chưa dùng (1)")

        val item = runBlocking { container.vouchers.allItems().single() }
        assertEquals("SHARE15", item.voucher.info.code)
        assertNotNull(item.wallet)
        assertEquals(null, item.wallet?.savedOnShopeeAt)
    }

    @Test fun `tinh giam gia va xoa voucher`() {
        ingest(
            VoucherInfo("Giảm lớn", "LON", discountType = DiscountType.PERCENT, discountPercent = 15.0, maxDiscount = 100_000, minOrder = 300_000),
            VoucherInfo("Giảm nhỏ", "NHO", discountType = DiscountType.FIXED, discountAmount = 20_000, minOrder = 0),
            VoucherInfo("Cần đơn to", "TO", discountType = DiscountType.FIXED, discountAmount = 200_000, minOrder = 2_000_000),
        )
        launch()
        waitFor("3 voucher trong máy")
        compose.onNodeWithText("Tính giảm giá").performClick()
        waitFor("Nhập giá trị đơn hàng")
        compose.onNode(hasSetTextAction() and hasText("Giá trị đơn hàng", substring = true)).performTextInput("500k")
        waitFor("Phù hợp nhất")
        compose.onNodeWithText("Tiết kiệm khoảng 75.000đ").assertIsDisplayed()
        shot("calculator")
        compose.onNodeWithText("Giảm lớn").performClick()
        waitFor("Chi tiết voucher")
        compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Xóa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Xóa").performClick()
        compose.onNodeWithText("Xóa voucher?").assertIsDisplayed()
        compose.onNodeWithText("Xóa").performClick()
        compose.waitUntil(10_000) { runBlocking { container.vouchers.allItems().size == 2 } }
    }

    @Test fun `tat ca man hinh deu mo duoc voi du lieu mau co nhan DEMO`() {
        runBlocking { container.vouchers.ingest(DemoData.vouchers(container.clock()), SourceId.DEMO, "DATA DEMO", Verification.NONE) }
        val first = runBlocking { container.vouchers.allItems().first { it.voucher.info.code == "DEMO-SAN15" }.voucher.id.also { container.vouchers.toggleFavorite(it) } }
        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { theme ->
            runBlocking { container.prefs.setTheme(theme) }
            container.pendingVoucherId.value = null
            launch()
            val name = theme.name.lowercase()
            waitFor("6 voucher trong máy")
            assertTrue(compose.onAllNodesWithText("DATA DEMO", substring = true).fetchSemanticsNodes().isNotEmpty())
            shot("home-$name")
            compose.onNodeWithText("Voucher").performClick()
            waitFor("6/6 voucher")
            shot("vouchers-$name")
            compose.onNodeWithText("Săn sale").performClick()
            waitFor("voucher liên quan")
            shot("hunt-$name")
            compose.onNodeWithText("Ví voucher").performClick()
            waitFor("Chưa dùng (1)")
            shot("wallet-$name")
            compose.onNodeWithText("Cá nhân").performClick()
            waitFor("Nguồn dữ liệu")
            shot("profile-$name")
            compose.onNodeWithText("Shopee Voucher Hub 1.", substring = true).performScrollTo()
            compose.onNodeWithText("không được Shopee bảo trợ", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Nguồn dữ liệu").performScrollTo().performClick()
            waitFor("App chưa kết nối sẵn nguồn tự động nào")
            shot("sources-$name")
            container.pendingVoucherId.value = first
            waitFor("Chi tiết voucher")
            waitFor("Theo dõi của bạn")
            shot("detail-$name")
            compose.onNodeWithContentDescription("Sửa").performClick()
            waitFor("Sửa voucher")
            shot("edit-$name")
            scenario!!.close()
        }
    }

    @Test fun `mo app tu thong bao dua toi dung voucher`() {
        val id = ingest(VoucherInfo("Từ thông báo", "NOTI")).single().id
        launch(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_VOUCHER_ID, id))
        waitFor("Chi tiết voucher")
        waitFor("NOTI")
        compose.onNodeWithText("Sao chép mã").assertIsDisplayed()
    }

    @Test fun `man hinh trong huong dan buoc tiep theo`() {
        launch()
        waitFor("Chưa có voucher nào")
        shot("empty")
        compose.onNodeWithContentDescription("Cập nhật voucher").performClick()
        waitFor("Chưa có nguồn tự động nào được bật")
        compose.onAllNodesWithText("Thêm voucher").onFirst().performClick()
        waitFor("Đọc voucher")
    }

    @Test fun `worker gui loi nhac dung mot lan va hen lan sau`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val now = System.currentTimeMillis()
        val id = ingest(VoucherInfo("Gấp", "GAP", discountType = DiscountType.FIXED, discountAmount = 1, startAt = now - 1000, endAt = now + 3_600_000)).single().id
        runBlocking { container.vouchers.toggleFavorite(id) }
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        fun posted() = manager.allNotifications.count { shadowOf(it).contentTitle.toString() == "Sắp hết hạn: Gấp" }
        repeat(2) {
            val worker = TestListenableWorkerBuilder<ReminderWorker>(app).build()
            assertEquals(ListenableWorker.Result.success(), runBlocking { worker.doWork() })
        }
        assertEquals(1, posted())
        app.getSystemService(NotificationManager::class.java).cancelAll()
        runBlocking { container.reminders.sendDue() }
        assertEquals("không nhắc lại", 0, posted())

        // Lịch sale luôn có mốc tiếp theo, nên phải có đúng một công việc đang hẹn và không có đồng bộ nền.
        runBlocking { container.vouchers.ensureCalendar(); container.reminders.reschedule(); container.reminders.updateSyncSchedule() }
        val work = WorkManager.getInstance(app)
        assertEquals(1, work.getWorkInfosForUniqueWork(Reminders.REMINDERS).get().count { it.state == WorkInfo.State.ENQUEUED })
        assertEquals(0, work.getWorkInfosForUniqueWork(Reminders.SYNC).get().count { !it.state.isFinished })
        runBlocking {
            container.sources.setEnabled(SourceId.PUBLIC, true)
            container.sources.setUrl(SourceId.PUBLIC, "https://example.com/feed.json")
            container.reminders.updateSyncSchedule()
        }
        assertEquals(1, work.getWorkInfosForUniqueWork(Reminders.SYNC).get().count { it.state == WorkInfo.State.ENQUEUED })
    }
}
