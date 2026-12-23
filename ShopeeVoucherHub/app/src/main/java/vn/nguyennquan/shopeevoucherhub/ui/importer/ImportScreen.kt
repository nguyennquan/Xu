package vn.nguyennquan.shopeevoucherhub.ui.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import vn.nguyennquan.shopeevoucherhub.AppContainer
import vn.nguyennquan.shopeevoucherhub.EditRequest
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.VoucherDraft
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.formatShort
import vn.nguyennquan.shopeevoucherhub.domain.toVnDate
import vn.nguyennquan.shopeevoucherhub.share.IncomingContent
import vn.nguyennquan.shopeevoucherhub.share.readClipboard
import vn.nguyennquan.shopeevoucherhub.share.readFile
import vn.nguyennquan.shopeevoucherhub.ui.HubNav
import vn.nguyennquan.shopeevoucherhub.ui.common.HubTopBar
import vn.nguyennquan.shopeevoucherhub.ui.common.HubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.common.SectionTitle
import vn.nguyennquan.shopeevoucherhub.ui.common.Ticket
import vn.nguyennquan.shopeevoucherhub.ui.common.VoucherStub
import vn.nguyennquan.shopeevoucherhub.ui.common.hubViewModel
import vn.nguyennquan.shopeevoucherhub.ui.common.toneOf

data class DraftRow(val draft: VoucherDraft, val selected: Boolean = true)

data class ImportState(
    val text: String = "",
    val rows: List<DraftRow> = emptyList(),
    val errors: List<String> = emptyList(),
    val source: SourceId = SourceId.MANUAL,
    val sourceName: String = "",
    val busy: Boolean = false,
    val finished: Boolean = false,
)

class ImportViewModel(container: AppContainer) : HubViewModel(container) {
    val state = MutableStateFlow(ImportState())

    fun setText(text: String) = state.update { it.copy(text = text.take(100_000)) }

    fun readText(text: String, sourceName: String) = act {
        state.update { it.copy(text = text.take(100_000), busy = true) }
        val drafts = withContext(Dispatchers.Default) { container.manualSource.read(text, container.clock().toVnDate()) }
        state.update { it.copy(rows = drafts.map(::DraftRow), errors = emptyList(), source = SourceId.MANUAL, sourceName = sourceName, busy = false) }
        if (drafts.isEmpty()) say("Không tìm thấy voucher trong văn bản này. Bạn có thể nhập tay.")
    }

    fun readUri(uri: Uri) = act {
        state.update { it.copy(busy = true, rows = emptyList(), errors = emptyList()) }
        try {
            val file = readFile(container.context, uri)
            val parsed = withContext(Dispatchers.Default) { container.fileSource.read(file.bytes, file.name) }
            state.update { it.copy(rows = parsed.drafts.map(::DraftRow), errors = parsed.errors, source = SourceId.FILE, sourceName = file.name) }
            if (parsed.drafts.isEmpty()) say("File không có voucher hợp lệ")
        } finally {
            state.update { it.copy(busy = false) }
        }
    }

    fun toggle(index: Int) = state.update { s ->
        s.copy(rows = s.rows.mapIndexed { i, row -> if (i == index) row.copy(selected = !row.selected) else row })
    }

    /** Mở form với dữ liệu bản nháp. Bản nháp chỉ rời danh sách sau khi người dùng thật sự lưu. */
    fun requestEdit(row: DraftRow) {
        container.editRequest = EditRequest(row.draft.info) { state.update { s -> s.copy(rows = s.rows.filterNot { it === row }) } }
    }

    fun save() = act {
        val current = state.value
        if (current.busy) return@act
        state.update { it.copy(busy = true) }
        try {
            val infos = current.rows.filter { it.selected }.map { it.draft.info }
            val summary = container.sources.ingestLocal(current.source, infos, current.sourceName)
            say("Thêm ${summary.added.size} voucher, cập nhật ${summary.updated}, trùng ${summary.unchanged}")
            state.update { it.copy(finished = true) }
        } finally {
            state.update { it.copy(busy = false) }
        }
    }
}

@Composable
fun ImportScreen(nav: HubNav) {
    val vm = hubViewModel { ImportViewModel(it) }
    val container = LocalContainer.current
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val incoming by container.pendingImport.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        when (val content = incoming) {
            is IncomingContent.Text -> vm.readText(content.text, "Chia sẻ từ ứng dụng khác")
            is IncomingContent.File -> vm.readUri(content.uri)
            null -> Unit
        }
        container.pendingImport.value = null
    }
    LaunchedEffect(state.finished) { if (state.finished) nav.back() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::readUri) }
    val selected = state.rows.count { it.selected }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        HubTopBar("Thêm voucher", nav::back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(
                    state.text, vm::setText, Modifier.fillMaxWidth(), minLines = 4, maxLines = 8,
                    label = { Text("Nội dung có voucher") },
                    supportingText = { Text("Nhiều voucher thì cách nhau một dòng trống") },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        val text = readClipboard(context)
                        if (text == null) container.messages.tryEmit("Clipboard đang trống") else vm.readText(text, "Dán từ clipboard")
                    }, Modifier.weight(1f)) { Text("Dán") }
                    Button({ vm.readText(state.text, "Nhập văn bản") }, Modifier.weight(1f), enabled = state.text.isNotBlank() && !state.busy) { Text("Đọc voucher") }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picker.launch(arrayOf("application/json", "text/*", "application/vnd.ms-excel", "application/octet-stream")) }, Modifier.weight(1f)) { Text("Chọn file") }
                    OutlinedButton({ nav.edit() }, Modifier.weight(1f)) { Text("Nhập tay") }
                }
                Text(
                    "File JSON hoặc CSV, mã hóa UTF-8, tối đa 5 MB.", Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.errors.isNotEmpty()) {
                item {
                    Column {
                        Text("Bỏ qua ${state.errors.size} mục bị lỗi", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                        state.errors.take(20).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (state.errors.size > 20) Text("và ${state.errors.size - 20} lỗi khác", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (state.rows.isNotEmpty()) {
                item { SectionTitle("Kiểm tra trước khi lưu") }
                itemsIndexed(state.rows) { index, row ->
                    DraftCard(row, { vm.toggle(index) }) {
                        vm.requestEdit(row)
                        nav.edit()
                    }
                }
            }
        }
        if (state.rows.isNotEmpty()) {
            Button(vm::save, Modifier.fillMaxWidth().padding(16.dp), enabled = selected > 0 && !state.busy) { Text("Lưu $selected voucher") }
        }
    }
}

@Composable
private fun DraftCard(row: DraftRow, onToggle: () -> Unit, onEdit: () -> Unit) {
    val info = row.draft.info
    Ticket(toneOf(info), onClick = onToggle, stub = { VoucherStub(info) }) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Checkbox(row.selected, { onToggle() })
            }
            Text(describe(info), style = MaterialTheme.typography.bodySmall)
            row.draft.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            TextButton(onEdit, contentPadding = PaddingValues(0.dp)) { Text("Sửa trước khi lưu") }
        }
    }
}

private fun describe(info: VoucherInfo): String = listOfNotNull(
    info.code?.let { "Mã $it" },
    info.minOrder?.let { "đơn từ ${formatShort(it)}" },
    info.startAt?.let { "mở ${formatDateTime(it)}" },
    info.endAt?.let { "hạn ${formatDateTime(it)}" },
    info.category.label,
).joinToString(", ")
