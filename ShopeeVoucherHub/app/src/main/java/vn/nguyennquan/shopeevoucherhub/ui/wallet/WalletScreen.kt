package vn.nguyennquan.shopeevoucherhub.ui.wallet

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.Tab
import vn.nguyennquan.shopeevoucherhub.ui.common.ConfirmDialog
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherCard
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel

enum class WalletFilter(val label: String) {
    TO_USE("Chưa dùng"), EXPIRING("Sắp hết hạn"), SAVED("Đã lưu trên Shopee"), USED("Đã dùng"), EXPIRED("Hết hạn");

    fun matches(item: VoucherItem, now: Long): Boolean {
        val wallet = item.wallet ?: return false
        val expired = item.voucher.statusAt(now) == VoucherStatus.EXPIRED
        return when (this) {
            TO_USE -> wallet.usedAt == null && !expired
            EXPIRING -> wallet.usedAt == null && !expired && (item.voucher.info.endAt ?: Long.MAX_VALUE) - now <= 3 * 24 * 3_600_000L
            SAVED -> wallet.savedOnShopeeAt != null && !expired
            USED -> wallet.usedAt != null
            EXPIRED -> expired
        }
    }
}

data class WalletData(val now: Long, val items: List<VoucherItem>)

class WalletViewModel(container: AppContainer) : HubViewModel(container) {
    val state = combine(container.vouchers.items, minutes()) { items, now ->
        WalletData(now, items.filter { it.wallet != null }.sortedBy { it.voucher.info.endAt ?: Long.MAX_VALUE })
    }.asUiState()

    fun toggleFavorite(id: String) = act { container.vouchers.toggleFavorite(id) }
    fun deleteExpired() = act { say("Đã xóa ${container.vouchers.deleteExpired(walletOnly = true)} voucher hết hạn") }
}

@Composable
fun WalletScreen(nav: HubNav) {
    val vm = hubViewModel { WalletViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(WalletFilter.TO_USE) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column {
        HubTopBar("Ví voucher")
        StateContent(state, vm::retry) { data ->
            if (data.items.isEmpty()) {
                Message(
                    "Ví đang trống", "Chạm vào hình trái tim trên voucher để lưu vào ví. App sẽ nhắc bạn trước khi voucher hết hạn.",
                    Modifier.fillMaxSize(), icon = R.drawable.ic_wallet, action = "Xem kho voucher", onAction = { nav.tab(Tab.VOUCHERS) },
                )
                return@StateContent
            }
            val shown = data.items.filter { filter.matches(it, data.now) }
            Column {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalletFilter.entries.forEach { option ->
                        FilterChip(option == filter, { filter = option }, { Text("${option.label} (${data.items.count { option.matches(it, data.now) }})") })
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (filter == WalletFilter.EXPIRED && shown.isNotEmpty()) {
                        item { TextButton({ confirming = true }) { Text("Xóa ${shown.size} voucher hết hạn") } }
                    }
                    items(shown, key = { it.voucher.id }) { item ->
                        VoucherCard(item, data.now, { nav.voucher(item.voucher.id) }, { vm.toggleFavorite(item.voucher.id) }) { WalletMarks(item) }
                    }
                    if (shown.isEmpty()) {
                        item { Text("Không có voucher trong nhóm này.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
    if (confirming) {
        ConfirmDialog("Xóa voucher hết hạn?", "Voucher và ghi chú của chúng sẽ bị xóa khỏi máy, không khôi phục được.", "Xóa", vm::deleteExpired) { confirming = false }
    }
}

@Composable
private fun WalletMarks(item: VoucherItem) {
    val wallet = item.wallet ?: return
    val marks = listOfNotNull("Đã dùng".takeIf { wallet.usedAt != null }, "Đã lưu trên Shopee (bạn xác nhận)".takeIf { wallet.savedOnShopeeAt != null })
    if (marks.isNotEmpty()) Text(marks.joinToString(", "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
    if (wallet.note.isNotBlank()) Text("Ghi chú: ${wallet.note}", maxLines = 2, style = MaterialTheme.typography.bodySmall)
}
