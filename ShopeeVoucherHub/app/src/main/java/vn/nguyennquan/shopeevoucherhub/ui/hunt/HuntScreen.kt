package vn.nguyennquan.shopeevoucherhub.ui.hunt

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.domain.SaleEvent
import vn.nguyennquan.shopeevoucherhub.domain.SaleKind
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.overlaps
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.domain.toVnDate
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.ConfirmDialog
import vn.nguyennquan.shopeevoucherhub.ui.common.Countdown
import vn.nguyennquan.shopeevoucherhub.ui.common.DateTimeField
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.Ticket
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherCard
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.theme.LocalHubColors
import vn.nguyennquan.shopeevoucherhub.ui.theme.PriceText
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID

/** Các nhóm voucher của một đợt sale. Một voucher có thể nằm trong nhiều nhóm. */
enum class HuntGroup(val label: String) {
    RELATED("Liên quan"), ACTIVE("Đang hoạt động"), UPCOMING("Sắp mở"), RELEASED("Đã phát hành"), UPDATED("Mới cập nhật");

    fun matches(item: VoucherItem, now: Long): Boolean = when (this) {
        RELATED -> true
        ACTIVE -> item.voucher.statusAt(now) == VoucherStatus.ACTIVE
        UPCOMING -> item.voucher.statusAt(now) == VoucherStatus.UPCOMING
        RELEASED -> item.voucher.info.startAt?.let { it <= now } == true
        UPDATED -> now - item.voucher.updatedAt <= 24 * 3_600_000L
    }
}

data class HuntEvent(val event: SaleEvent, val vouchers: List<VoucherItem>)
data class HuntData(val now: Long, val months: List<Pair<YearMonth, List<HuntEvent>>>)

class HuntViewModel(container: AppContainer) : HubViewModel(container) {
    val state = combine(
        container.vouchers.items, container.vouchers.eventsFrom(container.clock()), minutes(),
    ) { items, events, now ->
        val sorted = items.sortedBy { it.voucher.info.startAt ?: Long.MAX_VALUE }
        HuntData(
            now,
            events.filter { it.endAt > now }
                .map { event -> HuntEvent(event, sorted.filter { it.voucher.info.overlaps(event) }) }
                .groupBy { YearMonth.from(it.event.startAt.toVnDate()) }.toSortedMap().toList(),
        )
    }.asUiState()

    fun toggleFavorite(id: String) = act { container.vouchers.toggleFavorite(id) }
    fun addEvent(event: SaleEvent) = act { container.vouchers.addEvent(event) }
    fun deleteEvent(id: String) = act { container.vouchers.deleteEvent(id) }
}

@Composable
fun HuntScreen(nav: HubNav) {
    val vm = hubViewModel { HuntViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var group by rememberSaveable { mutableStateOf(HuntGroup.RELATED) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SaleEvent?>(null) }

    Column {
        HubTopBar("Săn sale") {
            IconButton({ adding = true }) { Icon(Icons.Default.Add, "Thêm đợt sale") }
        }
        StateContent(state, vm::retry) { data ->
            if (data.months.isEmpty()) {
                Message("Chưa có đợt sale", "Thêm đợt sale bạn muốn theo dõi.", action = "Thêm đợt sale", onAction = { adding = true })
                return@StateContent
            }
            val index = data.months.indexOfFirst { it.first.toString() == month }.coerceAtLeast(0)
            val events = data.months[index].second
            val open = events.firstOrNull { it.event.id == openId } ?: events.first()
            Column {
                ScrollableTabRow(index, containerColor = MaterialTheme.colorScheme.background, edgePadding = 8.dp) {
                    data.months.forEachIndexed { i, (ym, _) ->
                        Tab(i == index, { month = ym.toString(); openId = null }, text = { Text("Tháng ${ym.monthValue}/${ym.year}") })
                    }
                }
                LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    events.forEach { hunt ->
                        val selected = hunt === open
                        item(key = hunt.event.id) {
                            EventTicket(hunt, data.now, selected, { openId = hunt.event.id }, { deleting = hunt.event })
                        }
                        if (selected) {
                            item(key = "groups") { GroupChips(hunt, data.now, group) { group = it } }
                            val shown = hunt.vouchers.filter { group.matches(it, data.now) }
                            items(shown, key = { it.voucher.id }) { item ->
                                VoucherCard(item, data.now, { nav.voucher(item.voucher.id) }, { vm.toggleFavorite(item.voucher.id) }) {
                                    val start = item.voucher.info.startAt
                                    if (start != null && start > data.now) {
                                        Countdown(start, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            if (shown.isEmpty()) {
                                item(key = "empty") {
                                    Text(
                                        if (hunt.vouchers.isEmpty()) "Chưa có voucher nào trong máy có thời hạn trùng đợt sale này."
                                        else "Không có voucher trong nhóm này.",
                                        Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding) AddEventDialog({ vm.addEvent(it); month = YearMonth.from(it.startAt.toVnDate()).toString(); openId = it.id }) { adding = false }
    deleting?.let { event ->
        ConfirmDialog("Xóa đợt sale?", "\"${event.name}\" sẽ bị xóa khỏi lịch. Voucher không bị ảnh hưởng.", "Xóa", { vm.deleteEvent(event.id) }) { deleting = null }
    }
}

@Composable
private fun EventTicket(hunt: HuntEvent, now: Long, selected: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    val colors = LocalHubColors.current
    val tone = if (selected) colors.hero else colors.discount
    val event = hunt.event
    val date = event.startAt.toVnDate()
    Ticket(tone, onClick = onClick, stub = {
        Text("${date.dayOfMonth}/${date.monthValue}", color = tone.content, style = PriceText)
    }) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = MaterialTheme.typography.titleSmall)
            Text("${formatDateTime(event.startAt)} đến ${formatDateTime(event.endAt)}", style = MaterialTheme.typography.bodySmall)
            Text(
                if (event.estimated) "Lịch dự kiến, chưa được Shopee công bố" else "${event.kind.label}, bạn tự thêm",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("${hunt.vouchers.size} voucher liên quan", style = MaterialTheme.typography.bodySmall)
            if (selected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (now >= event.startAt) "Kết thúc sau " else "Bắt đầu sau ", style = MaterialTheme.typography.bodySmall)
                    Countdown(
                        if (now >= event.startAt) event.endAt else event.startAt,
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (!event.estimated) TextButton(onDelete, contentPadding = PaddingValues(0.dp)) { Text("Xóa đợt sale") }
            }
        }
    }
}

@Composable
private fun GroupChips(hunt: HuntEvent, now: Long, selected: HuntGroup, onSelect: (HuntGroup) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HuntGroup.entries.forEach { group ->
            FilterChip(group == selected, { onSelect(group) }, { Text("${group.label} (${hunt.vouchers.count { group.matches(it, now) }})") })
        }
    }
}

@Composable
private fun AddEventDialog(onAdd: (SaleEvent) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(SaleKind.FLASH_SALE) }
    var start by rememberSaveable { mutableStateOf<Long?>(null) }
    var end by rememberSaveable { mutableStateOf<Long?>(null) }
    val from = start
    val to = end
    val valid = name.isNotBlank() && from != null && to != null && from < to
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Thêm đợt sale") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Tên đợt sale") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SaleKind.entries.forEach { FilterChip(it == kind, { kind = it }, { Text(it.label) }) }
                }
                DateTimeField(start, { start = it }, "Bắt đầu", LocalTime.MIDNIGHT)
                DateTimeField(
                    end, { end = it }, "Kết thúc", LocalTime.of(23, 59),
                    error = if (from != null && to != null && from >= to) "Phải sau giờ bắt đầu" else null,
                )
            }
        },
        confirmButton = {
            TextButton({
                onAdd(SaleEvent("custom-${UUID.randomUUID()}", name.trim(), kind, from!!, to!!, estimated = false))
                onClose()
            }, enabled = valid) { Text("Thêm") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}
