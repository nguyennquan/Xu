package vn.nguyennquan.shopeevoucherhub.ui.profile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.BuildConfig
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.data.prefs.AppSettings
import vn.nguyennquan.shopeevoucherhub.data.prefs.ThemeMode
import vn.nguyennquan.shopeevoucherhub.demo.DemoData
import vn.nguyennquan.shopeevoucherhub.domain.NoticeGroup
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFile
import vn.nguyennquan.shopeevoucherhub.domain.formatShort
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.ConfirmDialog
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.detail.ToggleRow
import java.io.IOException

class ProfileViewModel(container: AppContainer) : HubViewModel(container) {
    val settings = container.prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setTheme(mode: ThemeMode) = act { container.prefs.setTheme(mode) }
    fun setGroup(group: NoticeGroup, enabled: Boolean) = changeNotices { container.prefs.setGroup(group, enabled) }
    fun setLeadHours(hours: Int) = changeNotices { container.prefs.setExpiringLeadHours(hours) }
    fun setBigFrom(amount: Long) = changeNotices { container.prefs.setBigDiscountFrom(amount) }
    fun reschedule() = changeNotices {}

    private fun changeNotices(change: suspend () -> Unit) = act {
        change()
        container.reminders.reschedule()
    }

    fun export(uri: Uri) = act {
        // Không xuất dữ liệu mẫu, để nó không quay lại app dưới dạng voucher thật.
        val vouchers = container.vouchers.allItems().map { it.voucher }.filter { it.source != SourceId.DEMO }
        try {
            withContext(Dispatchers.IO) {
                container.context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(VoucherFile.toJson(vouchers).toByteArray()) }
                    ?: throw IOException("null stream")
            }
            say("Đã xuất ${vouchers.size} voucher")
        } catch (_: IOException) {
            say("Không ghi được file")
        }
    }

    fun deleteExpired() = act { say("Đã xóa ${container.vouchers.deleteExpired(walletOnly = false)} voucher hết hạn") }

    fun loadDemo() = act {
        val summary = container.vouchers.ingest(DemoData.vouchers(container.clock()), SourceId.DEMO, "DATA DEMO", Verification.NONE)
        say("Đã nạp ${summary.added.size} voucher mẫu có nhãn DATA DEMO")
    }

    fun deleteDemo() = act { say("Đã xóa ${container.vouchers.deleteDemo()} voucher mẫu") }
}

@Composable
fun ProfileScreen(nav: HubNav) {
    val vm = hubViewModel { ProfileViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::export) }

    Column {
        HubTopBar("Cá nhân")
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LinkRow(R.drawable.ic_database, "Nguồn dữ liệu", "Bật tắt nguồn, xem nhật ký cập nhật", nav::sources)
            LinkRow(R.drawable.ic_import, "Thêm voucher", "Dán văn bản, chọn file JSON hoặc CSV, nhập tay", nav::import)
            LinkRow(R.drawable.ic_calculator, "Tính giảm giá", "Tìm voucher phù hợp nhất cho đơn hàng", nav::calculator)
            LinkRow(R.drawable.ic_external, "Xuất voucher ra file", "Lưu bản sao JSON để giữ lại hoặc chuyển máy") { exporter.launch("voucher-hub.json") }
            LinkRow(R.drawable.ic_ticket, "Xóa voucher hết hạn", "Dọn mọi voucher đã qua hạn dùng") { confirming = true }

            SectionTitle("Giao diện")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { FilterChip(it == settings.theme, { vm.setTheme(it) }, { Text(it.label) }) }
            }

            SectionTitle("Thông báo")
            NotificationPermission(vm::reschedule)
            NoticeGroup.entries.forEach { group ->
                ToggleRow(group.label, group.description, group in settings.notices.enabled) { vm.setGroup(group, it) }
                if (group == NoticeGroup.EXPIRING && group in settings.notices.enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 12, 24).forEach { FilterChip(it == settings.notices.expiringLeadHours, { vm.setLeadHours(it) }, { Text("Trước $it giờ") }) }
                    }
                }
                if (group == NoticeGroup.BIG_DISCOUNT && group in settings.notices.enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50_000L, 100_000L, 200_000L).forEach { FilterChip(it == settings.notices.bigDiscountFrom, { vm.setBigFrom(it) }, { Text("Từ ${formatShort(it)}") }) }
                    }
                }
            }
            Text(
                "Android có thể báo trễ vài phút khi máy tiết kiệm pin.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (DemoData.AVAILABLE) {
                SectionTitle("Dữ liệu mẫu (chỉ có ở bản Debug)")
                LinkRow(R.drawable.ic_ticket, "Nạp DATA DEMO", "Voucher giả để thử giao diện, luôn có nhãn DATA DEMO", vm::loadDemo)
                LinkRow(R.drawable.ic_ticket, "Xóa DATA DEMO", "Chỉ xóa voucher mẫu", vm::deleteDemo)
            }

            SectionTitle("Giới thiệu")
            Text("Shopee Voucher Hub ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Đây là ứng dụng hỗ trợ độc lập, không liên kết với Shopee và không được Shopee bảo trợ. " +
                    "App không đăng nhập Shopee, không đọc dữ liệu tài khoản và không tự nhận voucher thay bạn. " +
                    "Dữ liệu chỉ nằm trên máy này. Điều kiện cuối cùng luôn theo thông báo trên Shopee.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (confirming) {
        ConfirmDialog("Xóa voucher hết hạn?", "Mọi voucher đã qua hạn, kể cả trong ví, sẽ bị xóa khỏi máy.", "Xóa", vm::deleteExpired) { confirming = false }
    }
}

@Composable
private fun NotificationPermission(onGranted: () -> Unit) {
    val notifier = LocalContainer.current.notifier
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notifier.canPost()) }
    LifecycleResumeEffect(Unit) {
        val now = notifier.canPost()
        if (now && !allowed) onGranted()
        allowed = now
        onPauseOrDispose {}
    }
    fun openSettings() = context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    )
    // Android không hiện lại hộp xin quyền sau hai lần từ chối, khi đó phải mở phần cài đặt.
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted && notifier.canPost()
        if (allowed) onGranted() else openSettings()
    }
    if (allowed) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("App chưa được phép gửi thông báo, nên bạn sẽ không nhận được lời nhắc.", style = MaterialTheme.typography.bodyMedium)
            Button({
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) request.launch(Manifest.permission.POST_NOTIFICATIONS) else openSettings()
            }) { Text("Cho phép thông báo") }
        }
    }
}

@Composable
private fun LinkRow(@DrawableRes icon: Int, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
