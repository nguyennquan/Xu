package vn.nguyennquan.shopeevoucherhub.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.domain.SaleEvent
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherQuery
import vn.nguyennquan.shopeevoucherhub.domain.VoucherSort
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.maxPotential
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.domain.toVnDate
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.Tab
import vn.nguyennquan.shopeevoucherhub.ui.common.Countdown
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.Ticket
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherCard
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.theme.LocalHubColors
import vn.nguyennquan.shopeevoucherhub.ui.theme.PriceText

data class HomeSection(val title: String, val items: List<VoucherItem>, val more: VoucherQuery)

data class HomeData(
    val now: Long,
    val event: SaleEvent?,
    val total: Int,
    val active: Int,
    val lastUpdated: Long?,
    val sections: List<HomeSection>,
)

/** Một voucher có thể thuộc nhiều mục; mỗi mục hiện tối đa [limit] voucher. */
fun homeSections(items: List<VoucherItem>, now: Long, limit: Int = 3): List<HomeSection> {
    val usable = setOf(VoucherStatus.ACTIVE, VoucherStatus.UPCOMING, VoucherStatus.UNVERIFIED)
    val dayMs = 24 * 3_600_000L
    val expiring = VoucherQuery(statuses = setOf(VoucherStatus.ACTIVE), sort = VoucherSort.ENDING_SOON)
    val upcoming = VoucherQuery(statuses = setOf(VoucherStatus.UPCOMING), sort = VoucherSort.STARTING_SOON)
    val high = VoucherQuery(statuses = usable, sort = VoucherSort.DISCOUNT_HIGH)
    val freeship = high.copy(categories = setOf(VoucherCategory.FREESHIP, VoucherCategory.FREESHIP_XTRA))
    val newest = VoucherQuery(statuses = usable, sort = VoucherSort.NEWEST)
    return listOf(
        HomeSection("Sắp hết hạn trong 24 giờ", expiring.apply(items, now).filter { it.voucher.info.endAt!! - now <= dayMs }, expiring),
        HomeSection("Sắp phát hành", upcoming.apply(items, now), upcoming),
        HomeSection("Giảm nhiều nhất", high.apply(items, now).filter { it.voucher.info.maxPotential != null && !it.voucher.info.category.isFreeship }, high),
        HomeSection("Freeship nổi bật", freeship.apply(items, now), freeship),
        HomeSection("Mới cập nhật", newest.apply(items, now), newest),
    ).filter { it.items.isNotEmpty() }.map { it.copy(items = it.items.take(limit)) }
}

class HomeViewModel(container: AppContainer) : HubViewModel(container) {
    val refreshing = MutableStateFlow(false)

    val state = combine(
        container.vouchers.items, container.vouchers.eventsFrom(container.clock()), minutes(),
    ) { items, events, now ->
        HomeData(
            now, events.firstOrNull { it.endAt > now }, items.size,
            items.count { it.voucher.statusAt(now) == VoucherStatus.ACTIVE },
            items.maxOfOrNull { it.voucher.updatedAt }, homeSections(items, now),
        )
    }.asUiState()

    fun refresh() = act {
        if (refreshing.value) return@act
        refreshing.value = true
        try {
            val report = container.sources.sync()
            say(
                when {
                    !report.attempted -> "Chưa có nguồn tự động nào được bật. Mở Cá nhân, Nguồn dữ liệu để cấu hình."
                    report.errors.isNotEmpty() -> report.errors.joinToString("\n")
                    else -> "Thêm ${report.added.size} voucher, cập nhật ${report.updated}"
                }
            )
        } finally {
            refreshing.value = false
        }
    }

    fun toggleFavorite(id: String) = act { container.vouchers.toggleFavorite(id) }
}

@Composable
fun HomeScreen(nav: HubNav) {
    val vm = hubViewModel { HomeViewModel(it) }
    val container = LocalContainer.current
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    Column {
        HubTopBar("Shopee Voucher Hub") {
            IconButton(vm::refresh, enabled = !refreshing) {
                if (refreshing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = "Cập nhật voucher")
            }
        }
        StateContent(state, vm::retry) { data ->
            PullToRefreshBox(refreshing, vm::refresh, Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    data.event?.let { event -> item { NextSale(event, data.now) { nav.tab(Tab.HUNT) } } }
                    item { Actions(nav) }
                    item { Summary(data) }
                    if (data.sections.isEmpty()) {
                        item {
                            Message(
                                if (data.total == 0) "Chưa có voucher nào" else "Không còn voucher dùng được",
                                "Dán mã bạn thấy trên Shopee, chia sẻ tin nhắn vào đây hoặc nhập file. App sẽ nhắc trước giờ mở và trước khi hết hạn.",
                                action = "Thêm voucher", onAction = nav::import,
                            )
                        }
                    }
                    data.sections.forEach { section ->
                        voucherSection(section, data.now, nav, vm::toggleFavorite) {
                            container.pendingQuery.value = section.more
                            nav.tab(Tab.VOUCHERS)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.voucherSection(
    section: HomeSection, now: Long, nav: HubNav, onFavorite: (String) -> Unit, onMore: () -> Unit,
) {
    item(key = section.title) { SectionTitle(section.title, action = "Xem tất cả", onAction = onMore) }
    items(section.items, key = { "${section.title}-${it.voucher.id}" }) { item ->
        VoucherCard(item, now, { nav.voucher(item.voucher.id) }, { onFavorite(item.voucher.id) })
    }
}

@Composable
private fun NextSale(event: SaleEvent, now: Long, onClick: () -> Unit) {
    val hero = LocalHubColors.current.hero
    val date = event.startAt.toVnDate()
    val running = now >= event.startAt
    Ticket(hero, onClick = onClick, stub = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Ngày", color = hero.content, style = MaterialTheme.typography.labelMedium)
            Text("${date.dayOfMonth}/${date.monthValue}", color = hero.content, style = PriceText)
        }
    }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = MaterialTheme.typography.titleMedium)
            Text(if (running) "Đang diễn ra, kết thúc sau" else "Bắt đầu sau", style = MaterialTheme.typography.bodySmall)
            Countdown(if (running) event.endAt else event.startAt, color = MaterialTheme.colorScheme.primary)
            if (event.estimated) {
                Text(
                    "Lịch dự kiến, chưa được Shopee công bố",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Actions(nav: HubNav) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(nav::import, Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_import), null, Modifier.padding(end = 8.dp).size(20.dp))
            Text("Thêm voucher")
        }
        FilledTonalButton(nav::calculator, Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_calculator), null, Modifier.padding(end = 8.dp).size(20.dp))
            Text("Tính giảm giá")
        }
    }
}

@Composable
private fun Summary(data: HomeData) {
    if (data.total == 0) return
    Column {
        Text("${data.total} voucher trong máy, ${data.active} đang hoạt động", style = MaterialTheme.typography.bodyMedium)
        data.lastUpdated?.let {
            Text(
                "Cập nhật gần nhất ${formatDateTime(it)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
