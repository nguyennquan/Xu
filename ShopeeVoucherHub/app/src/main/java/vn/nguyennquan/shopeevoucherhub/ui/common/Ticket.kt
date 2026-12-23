package vn.nguyennquan.shopeevoucherhub.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.nguyennquan.shopeevoucherhub.domain.DiscountType
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.Verification
import vn.nguyennquan.shopeevoucherhub.domain.Voucher
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.VoucherItem
import vn.nguyennquan.shopeevoucherhub.domain.VoucherStatus
import vn.nguyennquan.shopeevoucherhub.domain.formatCountdown
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.formatPercent
import vn.nguyennquan.shopeevoucherhub.domain.formatShort
import vn.nguyennquan.shopeevoucherhub.domain.statusAt
import vn.nguyennquan.shopeevoucherhub.ui.theme.LocalHubColors
import vn.nguyennquan.shopeevoucherhub.ui.theme.PriceText
import vn.nguyennquan.shopeevoucherhub.ui.theme.Tone

val StubWidth = 104.dp

/** Hình tấm vé: bo góc, có hai khía tròn tại đường xé giữa cuống vé và thân vé. */
class TicketShape(private val stub: Dp, private val corner: Dp = 12.dp, private val notch: Dp = 7.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val body = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner.toPx()))) }
        val holes = Path().apply {
            addOval(Rect(Offset(stub.toPx(), 0f), notch.toPx()))
            addOval(Rect(Offset(stub.toPx(), size.height), notch.toPx()))
        }
        Outline.Generic(Path.combine(PathOperation.Difference, body, holes))
    }
}

/** Khung tấm vé dùng chung cho thẻ voucher, đợt sale và phần đếm ngược. */
@Composable
fun Ticket(
    tone: Tone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    stub: @Composable () -> Unit,
    body: @Composable BoxScope.() -> Unit,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(TicketShape(StubWidth))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(
            Modifier.width(StubWidth).fillMaxHeight().background(tone.container).padding(horizontal = 8.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) { stub() }
        Box(
            Modifier.weight(1f).fillMaxHeight().drawBehind {
                drawLine(
                    line, Offset(0f, 11.dp.toPx()), Offset(0f, size.height - 11.dp.toPx()), 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            },
        ) { body() }
    }
}

@Composable
fun toneOf(info: VoucherInfo): Tone = with(LocalHubColors.current) {
    when (info.discountType) {
        DiscountType.PERCENT, DiscountType.FIXED -> discount
        DiscountType.FREESHIP -> freeship
        DiscountType.COIN_CASHBACK -> coin
        DiscountType.OTHER -> neutral
    }
}

/** Ba dòng trên cuống vé: nhãn, con số lớn, ghi chú. Số nào nguồn không nêu thì không hiện. */
data class Headline(val label: String, val value: String, val note: String?)

fun VoucherInfo.headline(): Headline {
    val cap = maxDiscount?.let { "tối đa ${formatShort(it)}" }
    val percent = discountPercent?.let(::formatPercent)
    return when (discountType) {
        DiscountType.PERCENT -> Headline("Giảm", percent ?: "?", cap)
        DiscountType.FIXED -> Headline("Giảm", discountAmount?.let(::formatShort) ?: "?", null)
        DiscountType.FREESHIP -> when {
            percent != null -> Headline("Giảm phí ship", percent, cap)
            else -> Headline("Freeship", (maxDiscount ?: discountAmount)?.let(::formatShort) ?: "?", if (maxDiscount != null) "tối đa" else null)
        }
        DiscountType.COIN_CASHBACK -> Headline("Hoàn Xu", percent ?: discountAmount?.let(::formatShort) ?: "?", cap)
        DiscountType.OTHER -> Headline("Ưu đãi", "?", "chưa rõ mức giảm")
    }
}

@Composable
fun VoucherStub(info: VoucherInfo) {
    val headline = info.headline()
    val color = toneOf(info).content
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(headline.label, color = color, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Text(
            headline.value, color = color, maxLines = 1, textAlign = TextAlign.Center,
            style = PriceText.copy(fontSize = if (headline.value.length > 5) 21.sp else 28.sp),
        )
        headline.note?.let { Text(it, color = color, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
    }
}

@Composable
fun VoucherCard(
    item: VoucherItem,
    now: Long,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    val voucher = item.voucher
    val info = voucher.info
    Ticket(toneOf(info), modifier, onClick, stub = { VoucherStub(info) }) {
        // Nút yêu thích nằm đè ở góc để vùng chạm 48dp không đẩy các dòng chữ xuống.
        Box(Modifier.align(Alignment.TopEnd)) { FavoriteButton(item.wallet != null, onFavorite) }
        Column(
            Modifier.padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                info.title, Modifier.padding(end = 36.dp),
                style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(info.code?.let { "Mã $it" }, info.minOrder?.let { if (it == 0L) "Đơn từ 0đ" else "Đơn từ ${formatShort(it)}" } ?: "Chưa rõ đơn tối thiểu")
                    .joinToString(", "),
                Modifier.padding(end = 36.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            StatusLine(voucher, now)
            ProvenanceLine(voucher)
            footer?.invoke()
        }
    }
}

@Composable
fun FavoriteButton(saved: Boolean, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (saved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (saved) "Bỏ khỏi ví" else "Lưu vào ví",
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

fun statusText(voucher: Voucher, now: Long): String {
    val info = voucher.info
    return when (voucher.statusAt(now)) {
        VoucherStatus.UPCOMING -> "Mở sau ${coarse(info.startAt!! - now)}, lúc ${formatDateTime(info.startAt)}"
        VoucherStatus.ACTIVE -> {
            val left = info.endAt!! - now
            if (left < 24 * 3_600_000L) "Còn ${coarse(left)}, hết hạn ${formatDateTime(info.endAt)}" else "Hạn dùng ${formatDateTime(info.endAt)}"
        }
        VoucherStatus.EXPIRED -> "Đã hết hạn ${formatDateTime(info.endAt!!)}"
        VoucherStatus.UNVERIFIED -> "Chưa rõ hạn dùng"
        VoucherStatus.UNAVAILABLE -> "Nguồn báo không còn khả dụng"
    }
}

/** Khoảng thời gian làm tròn theo phút, dùng ở danh sách vì danh sách chỉ làm mới mỗi phút. */
private fun coarse(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(1)
    return when {
        minutes >= 1440 -> "${minutes / 1440} ngày"
        minutes >= 60 -> "${minutes / 60} giờ ${minutes % 60} phút"
        else -> "$minutes phút"
    }
}

@Composable
private fun StatusLine(voucher: Voucher, now: Long) {
    val status = voucher.statusAt(now)
    val color = when (status) {
        VoucherStatus.ACTIVE, VoucherStatus.UPCOMING -> MaterialTheme.colorScheme.onSurface
        VoucherStatus.EXPIRED, VoucherStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error
        VoucherStatus.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(statusText(voucher, now), color = color, style = MaterialTheme.typography.bodySmall)
}

/** Người dùng luôn thấy dữ liệu đến từ đâu và đã được xác minh hay chưa. */
@Composable
fun ProvenanceLine(voucher: Voucher) {
    if (voucher.source == SourceId.DEMO) {
        Text(
            "DATA DEMO, không phải voucher thật",
            Modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.error).padding(horizontal = 6.dp, vertical = 2.dp),
            color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelSmall,
        )
        return
    }
    val verified = if (voucher.verification == Verification.NONE) "chưa xác minh" else voucher.verification.label.lowercase()
    Text(
        "${voucher.sourceName}, $verified",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** Đồng hồ đếm ngược chạy theo giây. */
@Composable
fun Countdown(target: Long, modifier: Modifier = Modifier, style: TextStyle = PriceText, color: Color = Color.Unspecified) {
    val clock = LocalContainer.current.clock
    val now by produceState(clock(), target) {
        while (value < target) {
            delay(1_000 - clock() % 1_000)
            value = clock()
        }
    }
    Text(formatCountdown(target - now), modifier.heightIn(min = 24.dp), style = style, color = color)
}
