package vn.nguyennquan.shopeevoucherhub.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.data.local.VoucherHistoryEntity
import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.formatMoney
import vn.nguyennquan.shopeevoucherhub.domain.formatPercent
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.share.OpenResult
import vn.nguyennquan.shopeevoucherhub.share.ShopeeActions
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.ConfirmDialog
import vn.nguyennquan.shopeevoucherhub.ui.common.Countdown
import vn.nguyennquan.shopeevoucherhub.ui.common.FavoriteButton
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.ProvenanceLine
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.Ticket
import vn.nguyennquan.shopeevoucherhub.ui.common.UiState
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherStub
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.toneOf

data class DetailData(val now: Long, val item: VoucherItem?, val history: List<VoucherHistoryEntity>)

class DetailViewModel(container: AppContainer, private val id: String) : HubViewModel(container) {
    val state = combine(container.vouchers.item(id), container.vouchers.history(id), minutes()) { item, history, now ->
        DetailData(now, item, history)
    }.asUiState()

    fun toggleFavorite() = act { container.vouchers.toggleFavorite(id) }
    fun setSaved(saved: Boolean) = act { container.vouchers.setSavedOnShopee(id, saved) }
    fun setUsed(used: Boolean) = act { container.vouchers.setUsed(id, used) }
    fun setNote(note: String) = act {
        container.vouchers.setNote(id, note)
        say("Đã lưu ghi chú")
    }
    fun delete() = act {
        container.vouchers.delete(id)
        say("Đã xóa voucher")
    }
}

@Composable
fun DetailScreen(nav: HubNav, id: String) {
    val vm = hubViewModel { DetailViewModel(it, id) }
    val container = LocalContainer.current
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    val item = (state as? UiState.Ready)?.data?.item

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        HubTopBar("Chi tiết voucher", nav::back) {
            if (item != null) {
                IconButton({ ShopeeActions.share(context, item.voucher.info) }) { Icon(Icons.Default.Share, "Chia sẻ") }
                IconButton({ nav.edit(id) }) { Icon(Icons.Default.Edit, "Sửa") }
                IconButton({ confirming = true }) { Icon(Icons.Default.Delete, "Xóa") }
            }
        }
        StateContent(state, vm::retry) { data ->
            if (data.item == null) {
                Message("Voucher không còn trong máy", "Voucher này đã bị xóa.", Modifier.fillMaxSize(), action = "Quay lại", onAction = nav::back)
                return@StateContent
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Hero(data.item, data.now, vm::toggleFavorite)
                Buttons(
                    data.item,
                    onCopy = { code ->
                        ShopeeActions.copyCode(context, code)
                        container.messages.tryEmit("Đã sao chép mã $code")
                    },
                    onOpen = {
                        when (ShopeeActions.open(context, data.item.voucher.info.link)) {
                            OpenResult.SHOPEE_APP -> Unit
                            OpenResult.BROWSER -> container.messages.tryEmit("Chưa mở được app Shopee nên đã mở bằng trình duyệt")
                            OpenResult.FAILED -> container.messages.tryEmit("Máy chưa có app Shopee hoặc trình duyệt để mở link")
                        }
                    },
                )
                Facts(data.item)
                WalletPanel(data.item, vm)
                History(data.history)
            }
        }
    }
    if (confirming) {
        ConfirmDialog("Xóa voucher?", "Voucher, ghi chú và đánh dấu trong ví sẽ bị xóa khỏi máy.", "Xóa", { vm.delete(); nav.back() }) { confirming = false }
    }
}

@Composable
private fun Hero(item: VoucherItem, now: Long, onFavorite: () -> Unit) {
    val info = item.voucher.info
    val status = item.voucher.statusAt(now)
    Ticket(toneOf(info), stub = { VoucherStub(info) }) {
        Column(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 14.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(info.title, Modifier.weight(1f).padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)
                FavoriteButton(item.wallet != null, onFavorite)
            }
            Text(status.label, style = MaterialTheme.typography.bodyMedium)
            when (status) {
                VoucherStatus.UPCOMING -> Labeled("Mở sau") { Countdown(info.startAt!!, color = MaterialTheme.colorScheme.primary) }
                VoucherStatus.ACTIVE -> Labeled("Còn lại") { Countdown(info.endAt!!, color = MaterialTheme.colorScheme.primary) }
                else -> Unit
            }
            ProvenanceLine(item.voucher)
        }
    }
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun Buttons(item: VoucherItem, onCopy: (String) -> Unit, onOpen: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item.voucher.info.code?.let { code ->
            OutlinedButton({ onCopy(code) }, Modifier.weight(1f)) {
                Icon(painterResource(R.drawable.ic_copy), null, Modifier.padding(end = 8.dp).size(18.dp))
                Text("Sao chép mã", maxLines = 1)
            }
        }
        Button(onOpen, Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_external), null, Modifier.padding(end = 8.dp).size(18.dp))
            Text("Mở Shopee", maxLines = 1)
        }
    }
    Text(
        "Bạn tự lưu và áp dụng voucher trên Shopee. App này không thao tác thay bạn.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Facts(item: VoucherItem) {
    val voucher = item.voucher
    val info = voucher.info
    val missing = "Nguồn không cung cấp"
    val rows = buildList {
        add("Mã voucher" to (info.code ?: "Không có mã"))
        add("Loại" to "${info.category.label}, ${info.discountType.label.lowercase()}")
        if (info.discountType == DiscountType.PERCENT) add("Tỷ lệ giảm" to (info.discountPercent?.let(::formatPercent) ?: missing))
        info.discountAmount?.let { add((if (info.discountType == DiscountType.COIN_CASHBACK) "Số Xu hoàn" else "Số tiền giảm") to formatMoney(it).let { m -> if (info.discountType == DiscountType.COIN_CASHBACK) m.dropLast(1) + " Xu" else m }) }
        if (info.discountType != DiscountType.FIXED) add("Giảm tối đa" to (info.maxDiscount?.let(::formatMoney) ?: missing))
        add("Đơn tối thiểu" to (info.minOrder?.let(::formatMoney) ?: missing))
        add("Bắt đầu" to (info.startAt?.let(::formatDateTime) ?: missing))
        add("Kết thúc" to (info.endAt?.let(::formatDateTime) ?: missing))
        info.shopName?.let { add("Shop" to it) }
        info.industry?.let { add("Ngành hàng" to it) }
        info.conditions?.let { add("Điều kiện" to it) }
        info.link?.let { add("Link" to it) }
        add("Nguồn" to if (voucher.source == SourceId.DEMO) "DATA DEMO" else "${voucher.source.label}: ${voucher.sourceName}")
        add("Xác minh" to voucher.verification.label)
        add("Cập nhật" to formatDateTime(voucher.updatedAt))
    }
    SectionTitle("Thông tin")
    SelectionContainer {
        Column {
            rows.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(label, Modifier.width(112.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun WalletPanel(item: VoucherItem, vm: DetailViewModel) {
    SectionTitle("Theo dõi của bạn")
    val wallet = item.wallet
    ToggleRow("Tôi đã lưu voucher này trên Shopee", "Do bạn tự xác nhận, app không kiểm tra được", wallet?.savedOnShopeeAt != null, vm::setSaved)
    ToggleRow("Đã sử dụng", wallet?.usedAt?.let { "Đánh dấu lúc ${formatDateTime(it)}" }, wallet?.usedAt != null, vm::setUsed)
    var note by rememberSaveable(item.voucher.id, wallet?.note) { mutableStateOf(wallet?.note.orEmpty()) }
    OutlinedTextField(note, { note = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text("Ghi chú cá nhân") }, minLines = 2)
    if (note != wallet?.note.orEmpty()) TextButton({ vm.setNote(note.trim()) }) { Text("Lưu ghi chú") }
}

@Composable
fun ToggleRow(title: String, text: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun History(history: List<VoucherHistoryEntity>) {
    if (history.isEmpty()) return
    SectionTitle("Lịch sử")
    history.forEach { entry ->
        Text("${formatDateTime(entry.at)}  ${entry.action}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
