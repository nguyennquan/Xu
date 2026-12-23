package vn.nguyennquan.shopeevoucherhub.android

import android.app.Application
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import vn.nguyennquan.shopeevoucherhub.domain.Notice
import vn.nguyennquan.shopeevoucherhub.domain.NoticeGroup
import vn.nguyennquan.shopeevoucherhub.domain.ShopeeLink
import vn.nguyennquan.shopeevoucherhub.domain.fixed
import vn.nguyennquan.shopeevoucherhub.notify.Notifier
import vn.nguyennquan.shopeevoucherhub.share.IncomingContent
import vn.nguyennquan.shopeevoucherhub.share.OpenResult
import vn.nguyennquan.shopeevoucherhub.share.ShopeeActions

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ActionsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val link = "https://shopee.vn/m/sale"

    /** Đăng ký một Activity giả có thể mở link https, như app Shopee hoặc trình duyệt. */
    private fun install(packageName: String) {
        val component = ComponentName(packageName, "$packageName.Main")
        shadowOf(app.packageManager).addActivityIfNotPresent(component)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
            },
        )
    }

    private fun checkActivities() = shadowOf(app).checkActivities(true)

    @Test fun `mo bang app Shopee khi da cai`() {
        checkActivities()
        install(ShopeeLink.PACKAGE)
        assertEquals(OpenResult.SHOPEE_APP, ShopeeActions.open(app, link))
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(ShopeeLink.PACKAGE, intent.`package`)
        assertEquals(Uri.parse(link), intent.data)
    }

    @Test fun `chua cai Shopee thi mo trinh duyet`() {
        checkActivities()
        install("com.example.browser")
        assertEquals(OpenResult.BROWSER, ShopeeActions.open(app, link))
        assertNull(shadowOf(app).nextStartedActivity.`package`)
    }

    @Test fun `khong co app nao mo duoc`() {
        checkActivities()
        assertEquals(OpenResult.FAILED, ShopeeActions.open(app, link))
    }

    @Test fun `link la bi thay bang trang chu Shopee`() {
        ShopeeActions.open(app, "https://evil.com/shopee.vn")
        assertEquals(Uri.parse(ShopeeLink.HOME), shadowOf(app).nextStartedActivity.data)
    }

    @Test fun `sao chep va chia se`() {
        ShopeeActions.copyCode(app, "ABC10")
        val clip = (app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        assertEquals("ABC10", clip?.getItemAt(0)?.text)

        ShopeeActions.share(app, fixed("Giảm 50K", 50_000, min = 99_000).copy(code = "ABC10", link = link))
        val chooser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION") val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        val text = send.getStringExtra(Intent.EXTRA_TEXT)!!
        listOf("Giảm 50K", "Mã: ABC10", "99.000đ", link).forEach { assertTrue(it, it in text) }
    }

    @Test fun `nhan noi dung chia se`() {
        val text = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "Giảm 10K")
        assertEquals(IncomingContent.Text("Giảm 10K"), IncomingContent.from(text))
        val file = Uri.parse("content://files/1")
        assertEquals(IncomingContent.File(file), IncomingContent.from(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, file)))
        // file:// có thể trỏ vào database của chính app nên bị từ chối.
        assertNull(IncomingContent.from(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/x"))))
        assertNull(IncomingContent.from(Intent(Intent.ACTION_MAIN)))
    }

    // ----- Thông báo -----

    private val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
    private fun notices(count: Int) = (1..count).map { Notice("k$it", NoticeGroup.EXPIRING, 0, 1, "Tiêu đề $it", "Nội dung", "id$it") }

    @Test fun `chua cap quyen thi khong gui`() {
        Notifier(app).run {
            createChannels()
            assertEquals(false, canPost())
            post(notices(1))
        }
        assertEquals(0, manager.size())
    }

    @Test fun `gui tung thong bao, qua nhieu thi gop`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val notifier = Notifier(app).apply { createChannels() }
        assertEquals(NoticeGroup.entries.size, manager.notificationChannels.size)
        notifier.post(notices(2))
        assertEquals(2, manager.size())
        app.getSystemService(NotificationManager::class.java).cancelAll()
        notifier.post(notices(10))
        assertEquals(1, manager.size())
        assertEquals("Sắp hết hạn: 10 mục", shadowOf(manager.allNotifications.single()).contentTitle)
    }
}
