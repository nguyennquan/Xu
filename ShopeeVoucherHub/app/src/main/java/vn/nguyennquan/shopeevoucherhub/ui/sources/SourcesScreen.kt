package vn.nguyennquan.shopeevoucherhub.ui.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.data.local.DataSourceLogEntity
import vn.nguyennquan.shopeevoucherhub.data.repo.SourceState
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.StateContent
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.detail.ToggleRow

data class SourcesData(val states: List<SourceState>, val logs: List<DataSourceLogEntity>)

class SourcesViewModel(container: AppContainer) : HubViewModel(container) {
    val busy = MutableStateFlow(false)
    val state = combine(container.sources.states, container.sources.logs) { states, logs -> SourcesData(states, logs) }.asUiState()

    fun setEnabled(id: SourceId, enabled: Boolean) = act {
        container.sources.setEnabled(id, enabled)
        container.reminders.updateSyncSchedule()
    }

    fun setUrl(id: SourceId, url: String) = act {
        if (url.isNotBlank() && !url.trim().startsWith("https://", ignoreCase = true)) {
            say("Địa chỉ phải bắt đầu bằng https://")
            return@act
        }
        container.sources.setUrl(id, url)
        container.reminders.updateSyncSchedule()
        say("Đã lưu địa chỉ nguồn")
    }

    fun sync() = act {
        busy.value = true
        try {
            val report = container.sources.sync()
            say(
                when {
                    !report.attempted -> "Chưa có nguồn nào vừa được bật vừa có địa chỉ"
                    report.errors.isNotEmpty() -> report.errors.joinToString("\n")
                    else -> "Thêm ${report.added.size} voucher, cập nhật ${report.updated}"
                }
            )
        } finally {
            busy.value = false
        }
    }
}

@Composable
fun SourcesScreen(nav: HubNav) {
    val vm = hubViewModel { SourcesViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        HubTopBar("Nguồn dữ liệu", nav::back)
        StateContent(state, vm::retry) { data ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        "App chưa kết nối sẵn nguồn tự động nào, nên không có đủ mọi voucher của Shopee. Bạn chọn nguồn nào được dùng ở đây.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                items(data.states, key = { it.source.id }) { SourceCard(it, vm) }
                item { Button(vm::sync, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Đang tải" else "Tải từ các nguồn đang bật") } }
                if (data.logs.isNotEmpty()) {
                    item { SectionTitle("Nhật ký") }
                    items(data.logs, key = { "log-${it.id}" }) { log ->
                        Column {
                            Text("${formatDateTime(log.at)}  ${log.source.label}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (log.success) "Thêm ${log.added}, cập nhật ${log.updated} (${log.message})" else log.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (log.success) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(state: SourceState, vm: SourcesViewModel) {
    val id = state.source.id
    val status = when {
        !state.config.enabled -> "Đang tắt"
        !state.ready -> "Chưa cấu hình địa chỉ"
        else -> "Đang bật"
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            ToggleRow(id.label, status, state.config.enabled) { vm.setEnabled(id, it) }
            Text(state.source.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (id.isRemote && state.config.enabled) {
                val saved = state.config.url.orEmpty()
                var url by rememberSaveable(id, saved) { mutableStateOf(saved) }
                OutlinedTextField(
                    url, { url = it.trim() }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true,
                    label = { Text("Địa chỉ https:// của file JSON") },
                    supportingText = { Text("Không nhập API key hoặc mật khẩu vào đây") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (url != saved) TextButton({ vm.setUrl(id, url) }) { Text("Lưu địa chỉ") }
            }
        }
    }
}
