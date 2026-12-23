package vn.nguyennquan.shopeevoucherhub.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Shopee Việt Nam dùng giờ Việt Nam, nên mọi mốc giờ được hiểu theo múi giờ này dù máy đặt ở đâu. */
val VN_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

private val DATE_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val INPUT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

fun LocalDateTime.toVnMillis(): Long = atZone(VN_ZONE).toInstant().toEpochMilli()
fun LocalDate.startOfDayVn(): Long = atStartOfDay().toVnMillis()
fun LocalDate.endOfDayVn(): Long = atTime(LocalTime.of(23, 59, 59)).toVnMillis()
fun Long.toVnDateTime(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), VN_ZONE)
fun Long.toVnDate(): LocalDate = toVnDateTime().toLocalDate()

fun formatDateTime(millis: Long): String = millis.toVnDateTime().format(DATE_TIME)
fun formatDate(millis: Long): String = millis.toVnDateTime().format(DATE)

/** Định dạng dùng trong ô nhập của form: dd/MM/yyyy HH:mm. */
fun formatInput(millis: Long): String = millis.toVnDateTime().format(INPUT)

fun formatCountdown(remainingMillis: Long): String {
    val total = (remainingMillis / 1000).coerceAtLeast(0)
    val days = total / 86_400
    val clock = "%02d:%02d:%02d".format(total % 86_400 / 3600, total % 3600 / 60, total % 60)
    return if (days > 0) "$days ngày $clock" else clock
}
