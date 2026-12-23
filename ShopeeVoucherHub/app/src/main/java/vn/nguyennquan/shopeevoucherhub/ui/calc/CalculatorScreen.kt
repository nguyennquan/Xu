package vn.nguyennquan.shopeevoucherhub.ui.calc

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.domain.Estimate
import vn.nguyennquan.shopeevoucherhub.domain.OrderInput
import vn.nguyennquan.shopeevoucherhub.domain.RankedVoucher
import vn.nguyennquan.shopeevoucherhub.domain.Ranking
import vn.nguyennquan.shopeevoucherhub.domain.VoucherRanker
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatMoney
import vn.nguyennquan.shopeevoucherhub.domain.formatNumber
import vn.nguyennquan.shopeevoucherhub.domain.parseMoney
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.Message
import vn.nguyennquan.shopeevoucherhub.ui.common.MoneyField
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherCard
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.R

data class CalcInput(val order: String = "", val shipping: String = "", val industry: String? = null)
data class CalcData(val now: Long, val total: Int, val industries: List<String>, val ranking: Ranking?)

class CalculatorViewModel(container: AppContainer) : HubViewModel(container) {
    val input = MutableStateFlow(CalcInput())

    val state = combine(container.vouchers.items, input, minutes()) { items, input, now ->
        val order = parseMoney(input.order)?.takeIf { it > 0 }
        // Voucher đã hết hạn không giúp gì cho đơn hàng hiện tại nên không đưa vào so sánh.
        val usable = items.filter { it.voucher.statusAt(now) != VoucherStatus.EXPIRED && it.voucher.statusAt(now) != VoucherStatus.UNAVAILABLE && it.wallet?.usedAt == null }
        CalcData(
            now, items.size, usable.mapNotNull { it.voucher.info.industry }.distinct().sorted(),
            order?.let { VoucherRanker.rank(usable, OrderInput(it, parseMoney(input.shipping), input.industry), now) },
        )
    }.asUiState()

    fun toggleFavorite(id: String) = act { container.vouchers.toggleFavorite(id) }
}

@Composable
fun CalculatorScreen(nav: HubNav) {
    val vm = hubViewModel { CalculatorViewModel(it) }
    val input by vm.input.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        HubTopBar("Tính giảm giá", nav::back)
        StateContent(state, vm::retry) { data ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    MoneyField(input.order, { vm.input.value = input.copy(order = it) }, "Giá trị đơn hàng, ví dụ 350k")
                    MoneyField(input.shipping, { vm.input.value = input.copy(shipping = it) }, "Phí vận chuyển (để tính Freeship)")
                    if (data.industries.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            data.industries.forEach { name ->
                                FilterChip(name == input.industry, { vm.input.value = input.copy(industry = name.takeIf { it != input.industry }) }, { Text(name) })
                            }
                        }
                    }
                    Text(
                        "Mức tiết kiệm là ước tính cho từng voucher riêng lẻ, không cộng dồn và không đảm bảo voucher áp dụng được khi thanh toán.",
                        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val ranking = data.ranking
                when {
                    data.total == 0 -> item { Message("Chưa có voucher để so sánh", "Thêm voucher trước, sau đó nhập giá trị đơn hàng.", action = "Thêm voucher", onAction = nav::import) }
                    ranking == null -> item { Message("Nhập giá trị đơn hàng", "App sẽ xếp voucher tiết kiệm nhiều nhất lên đầu.", icon = R.drawable.ic_calculator) }
                    else -> {
                        val best = ranking.best
                        val top = (best?.estimate as? Estimate.Eligible)?.amount ?: 0
                        group("Phù hợp nhất", listOfNotNull(best), data.now, top, nav, vm)
                        group("Cũng dùng được", ranking.eligible.filter { it !== best }, data.now, top, nav, vm)
                        group("Chưa đủ điều kiện", ranking.notEligible, data.now, top, nav, vm)
                        group("Thiếu dữ liệu để tính", ranking.unknown, data.now, top, nav, vm)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.group(
    title: String, rows: List<RankedVoucher>, now: Long, top: Long, nav: HubNav, vm: CalculatorViewModel,
) {
    if (rows.isEmpty()) return
    item(key = title) { SectionTitle(title) }
    items(rows, key = { it.item.voucher.id }) { row ->
        val id = row.item.voucher.id
        VoucherCard(row.item, now, { nav.voucher(id) }, { vm.toggleFavorite(id) }) { EstimateLine(row.estimate, top) }
    }
}

@Composable
private fun EstimateLine(estimate: Estimate, top: Long) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        when (estimate) {
            is Estimate.Eligible -> {
                Text(
                    if (estimate.isCoins) "Hoàn khoảng ${formatNumber(estimate.amount)} Xu" else "Tiết kiệm khoảng ${formatMoney(estimate.amount)}",
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
                // Thanh so sánh chỉ có nghĩa giữa các voucher giảm tiền; Xu không quy đổi ra tiền.
                if (!estimate.isCoins && top > 0) {
                    LinearProgressIndicator({ (estimate.amount.toFloat() / top).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                estimate.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            is Estimate.NotEligible -> estimate.reasons.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            is Estimate.Unknown -> Text(estimate.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
