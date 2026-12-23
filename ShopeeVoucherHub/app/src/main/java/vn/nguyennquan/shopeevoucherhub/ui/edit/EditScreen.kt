package vn.nguyennquan.shopeevoucherhub.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.VoucherCategory
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceDisabledException
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.DateTimeField
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.MoneyField
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.detail.ToggleRow
import java.time.LocalTime

class EditViewModel(container: AppContainer, private val id: String?) : HubViewModel(container) {
    private val request = container.editRequest.takeIf { id == null }.also { container.editRequest = null }
    val form = MutableStateFlow(request?.let { EditForm.from(it.info, confirmed = false) } ?: EditForm())
    val showErrors = MutableStateFlow(false)
    val done = MutableStateFlow(false)
    private var saving = false

    init {
        if (id != null) {
            act {
                container.vouchers.item(id).first()?.voucher?.let {
                    form.value = EditForm.from(it.info, it.verification != Verification.NONE)
                }
            }
        }
    }

    fun save() {
        if (form.value.errors().isNotEmpty()) {
            showErrors.value = true
            say("Còn ô chưa đúng, hãy kiểm tra lại")
            return
        }
        if (saving) return
        saving = true
        act {
            try {
                if (id == null && container.sources.currentStates().none { it.source.id == SourceId.MANUAL && it.config.enabled }) {
                    throw SourceDisabledException(SourceId.MANUAL)
                }
                val value = form.value
                container.vouchers.saveManual(id, value.toInfo(), if (value.confirmed) Verification.USER else Verification.NONE)
                request?.onSaved?.invoke()
                say("Đã lưu voucher")
                done.value = true
            } finally {
                saving = false
            }
        }
    }
}

@Composable
fun EditScreen(nav: HubNav, id: String?) {
    val vm = hubViewModel { EditViewModel(it, id) }
    val form by vm.form.collectAsStateWithLifecycle()
    val showErrors by vm.showErrors.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) nav.back() }
    val errors = if (showErrors) form.errors() else emptyMap()
    fun update(value: EditForm) {
        vm.form.value = value
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        HubTopBar(if (id == null) "Nhập voucher" else "Sửa voucher", nav::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextInput(form.title, { update(form.copy(title = it.take(200))) }, "Tên voucher", errors[Field.TITLE])
            TextInput(
                form.code, { update(form.copy(code = it.take(40).filterNot(Char::isWhitespace))) }, "Mã voucher (nếu có)",
                options = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            )
            SectionTitle("Mức giảm")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiscountType.entries.forEach { FilterChip(it == form.type, { update(form.copy(type = it)) }, { Text(it.label) }) }
            }
            if (form.usesPercent) {
                TextInput(
                    form.percent, { update(form.copy(percent = it.take(6))) },
                    if (form.type == DiscountType.FREESHIP) "Phần trăm phí ship được giảm (nếu có)" else "Phần trăm",
                    errors[Field.PERCENT], KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            if (form.usesAmount) {
                MoneyField(
                    form.amount, { update(form.copy(amount = it)) },
                    if (form.type == DiscountType.FIXED) "Số tiền giảm" else "Hoặc số Xu cố định", error = errors[Field.AMOUNT],
                )
            }
            if (form.usesMax) MoneyField(form.maxDiscount, { update(form.copy(maxDiscount = it)) }, "Giảm tối đa", error = errors[Field.MAX])
            MoneyField(form.minOrder, { update(form.copy(minOrder = it)) }, "Đơn tối thiểu (0 nếu không yêu cầu)", error = errors[Field.MIN_ORDER])

            SectionTitle("Thời hạn")
            DateTimeField(form.startAt, { update(form.copy(startAt = it)) }, "Bắt đầu", LocalTime.MIDNIGHT)
            DateTimeField(form.endAt, { update(form.copy(endAt = it)) }, "Kết thúc", LocalTime.of(23, 59), error = errors[Field.END])

            SectionTitle("Phân loại")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoucherCategory.entries.forEach { FilterChip(it == form.category, { update(form.copy(category = it)) }, { Text(it.label) }) }
            }
            TextInput(form.shop, { update(form.copy(shop = it.take(100))) }, "Shop áp dụng (nếu có)")
            TextInput(form.industry, { update(form.copy(industry = it.take(100))) }, "Ngành hàng (nếu có)")
            TextInput(form.link, { update(form.copy(link = it.trim())) }, "Link Shopee (nếu có)", errors[Field.LINK], KeyboardOptions(keyboardType = KeyboardType.Uri))
            TextInput(form.conditions, { update(form.copy(conditions = it.take(2000))) }, "Điều kiện", singleLine = false)
            ToggleRow(
                "Tôi đã xem voucher này trên Shopee", "Bật nếu bạn đã tự kiểm tra thông tin là đúng",
                form.confirmed, { update(form.copy(confirmed = it)) },
            )
        }
        Button(vm::save, Modifier.fillMaxWidth().padding(16.dp)) { Text("Lưu voucher") }
    }
}

@Composable
private fun TextInput(
    value: String, onChange: (String) -> Unit, label: String, error: String? = null,
    options: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), singleLine: Boolean = true,
) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine,
        isError = error != null, supportingText = error?.let { { Text(it) } }, keyboardOptions = options,
    )
}
