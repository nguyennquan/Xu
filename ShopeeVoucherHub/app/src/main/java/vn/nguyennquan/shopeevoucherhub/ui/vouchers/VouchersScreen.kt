package vn.nguyennquan.shopeevoucherhub.ui.vouchers

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherQuery
import vn.nguyennquan.shopeevoucherhub.domain.VoucherSort
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatShort
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherCard
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel

data class VouchersData(val now: Long, val items: List<VoucherItem>, val total: Int, val industries: List<String>)

class VouchersViewModel(container: AppContainer) : HubViewModel(container) {
    val query = MutableStateFlow(VoucherQuery())

    val state = combine(container.vouchers.items, query, minutes()) { items, query, now ->
        VouchersData(now, query.apply(items, now), items.size, items.mapNotNull { it.voucher.info.industry }.distinct().sorted())
    }.asUiState()

    fun toggleFavorite(id: String) = act { container.vouchers.toggleFavorite(id) }
}

@Composable
fun VouchersScreen(nav: HubNav) {
    val vm = hubViewModel { VouchersViewModel(it) }
    val container = LocalContainer.current
    val query by vm.query.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }

    // Trang chủ mở màn hình này với bộ lọc đặt sẵn.
    val preset by container.pendingQuery.collectAsStateWithLifecycle()
    LaunchedEffect(preset) {
        preset?.let {
            vm.query.value = it
            container.pendingQuery.value = null
        }
    }

    Column {
        HubTopBar("Kho voucher") {
            IconButton({ nav.edit() }) { Icon(Icons.Default.Add, "Nhập voucher bằng tay") }
        }
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query.text, { vm.query.value = query.copy(text = it) }, Modifier.weight(1f), singleLine = true,
                placeholder = { Text("Tên, mã, shop, ngành hàng") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.text.isNotEmpty()) {
                        IconButton({ vm.query.value = query.copy(text = "") }) { Icon(Icons.Default.Close, "Xóa từ khóa") }
                    }
                },
            )
            IconButton({ showFilters = true }) {
                BadgedBox({ if (query.activeFilterCount > 0) Badge { Text("${query.activeFilterCount}") } }) {
                    Icon(painterResource(R.drawable.ic_filter), "Bộ lọc")
                }
            }
        }
        StatusChips(query) { vm.query.value = it }
        StateContent(state, vm::retry) { data ->
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { ResultLine(data, query) { vm.query.value = it } }
                items(data.items, key = { it.voucher.id }) { item ->
                    VoucherCard(item, data.now, { nav.voucher(item.voucher.id) }, { vm.toggleFavorite(item.voucher.id) })
                }
                if (data.items.isEmpty()) {
                    item {
                        if (data.total == 0) {
                            Message("Kho đang trống", "Thêm voucher đầu tiên bằng cách dán văn bản, nhập tay hoặc chọn file.", action = "Thêm voucher", onAction = nav::import)
                        } else {
                            Message("Không có voucher phù hợp", "Thử bớt điều kiện lọc hoặc đổi từ khóa.", action = "Bỏ lọc", onAction = { vm.query.value = VoucherQuery(sort = query.sort) })
                        }
                    }
                }
            }
            if (showFilters) FilterSheet(query, data.industries, { vm.query.value = it }) { showFilters = false }
        }
    }
}

@Composable
private fun StatusChips(query: VoucherQuery, onChange: (VoucherQuery) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(VoucherStatus.ACTIVE, VoucherStatus.UPCOMING, VoucherStatus.UNVERIFIED, VoucherStatus.EXPIRED).forEach { status ->
            FilterChip(status in query.statuses, { onChange(query.copy(statuses = query.statuses.toggle(status))) }, { Text(status.label) })
        }
    }
}

@Composable
private fun ResultLine(data: VouchersData, query: VoucherQuery, onChange: (VoucherQuery) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${data.items.size}/${data.total} voucher", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Box {
            TextButton({ open = true }) { Text("Xếp theo: ${query.sort.label.lowercase()}") }
            DropdownMenu(open, { open = false }) {
                VoucherSort.entries.forEach { sort ->
                    DropdownMenuItem({ Text(sort.label) }, { open = false; onChange(query.copy(sort = sort)) })
                }
            }
        }
    }
}

@Composable
private fun FilterSheet(query: VoucherQuery, industries: List<String>, onChange: (VoucherQuery) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Bộ lọc", style = MaterialTheme.typography.titleLarge)
            FilterGroup("Loại voucher") {
                VoucherCategory.entries.forEach { category ->
                    FilterChip(category in query.categories, { onChange(query.copy(categories = query.categories.toggle(category))) }, { Text(category.label) })
                }
            }
            if (industries.isNotEmpty()) {
                FilterGroup("Ngành hàng") {
                    industries.forEach { name ->
                        FilterChip(query.industry == name, { onChange(query.copy(industry = name.takeIf { it != query.industry })) }, { Text(name) })
                    }
                }
            }
            FilterGroup("Giảm được từ") {
                listOf(20_000L, 50_000L, 100_000L, 200_000L).forEach { amount ->
                    FilterChip(query.minDiscount == amount, { onChange(query.copy(minDiscount = amount.takeIf { it != query.minDiscount })) }, { Text(formatShort(amount)) })
                }
            }
            FilterGroup("Đơn tối thiểu không quá") {
                listOf(0L, 99_000L, 200_000L, 500_000L).forEach { amount ->
                    FilterChip(query.maxMinOrder == amount, { onChange(query.copy(maxMinOrder = amount.takeIf { it != query.maxMinOrder })) }, { Text(formatShort(amount)) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton({ onChange(VoucherQuery(text = query.text, sort = query.sort)) }, Modifier.weight(1f)) { Text("Bỏ lọc") }
                Button(onClose, Modifier.weight(1f)) { Text("Xem kết quả") }
            }
        }
    }
}

@Composable
private fun FilterGroup(title: String, chips: @Composable () -> Unit) {
    Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value
