package vn.nguyennquan.shopeevoucherhub.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.toVnDateTime
import vn.nguyennquan.shopeevoucherhub.domain.toVnMillis
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Chọn ngày rồi chọn giờ, theo giờ Việt Nam. */
@Composable
fun DateTimeField(
    value: Long?,
    onChange: (Long?) -> Unit,
    label: String,
    defaultTime: LocalTime,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    var pickingDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val clock = LocalContainer.current.clock

    OutlinedTextField(
        value?.let(::formatDateTime) ?: "Chưa đặt", {}, modifier.fillMaxWidth(), readOnly = true, singleLine = true,
        label = { Text(label) }, isError = error != null, supportingText = error?.let { { Text(it) } },
        trailingIcon = {
            Row {
                if (value != null) IconButton({ onChange(null) }) { Icon(Icons.Default.Close, "Xóa $label") }
                IconButton({ pickingDate = true }) { Icon(Icons.Default.DateRange, "Chọn $label") }
            }
        },
    )

    if (pickingDate) {
        // DatePicker của Material tính ngày theo UTC, nên phải đổi qua lại ở múi giờ UTC.
        val initial = (value ?: clock()).toVnDateTime().toLocalDate()
        val state = rememberDatePickerState(initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton({
                    pickingDate = false
                    pickedDate = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                }) { Text("Chọn giờ") }
            },
            dismissButton = { TextButton({ pickingDate = false }) { Text("Hủy") } },
        ) { DatePicker(state) }
    }
    pickedDate?.let { date ->
        val initial = value?.toVnDateTime()?.toLocalTime() ?: defaultTime
        val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            title = { Text("Giờ Việt Nam") },
            text = { Column { TimeInput(state) } },
            confirmButton = {
                TextButton({
                    pickedDate = null
                    onChange(date.atTime(state.hour, state.minute).toVnMillis())
                }) { Text("Xong") }
            },
            dismissButton = { TextButton({ pickedDate = null }) { Text("Hủy") } },
        )
    }
}
