package vn.nguyennquan.shopeevoucherhub.domain

enum class NoticeGroup(val label: String, val description: String) {
    NEW("Voucher mới", "Khi đồng bộ tự động có voucher mới"),
    UPCOMING("Sắp phát hành", "Trước giờ phát hành 15 phút"),
    SALE("Giờ sale", "Trước đợt sale 30 phút"),
    EXPIRING("Sắp hết hạn", "Voucher trong ví chưa dùng sắp hết hạn"),
    BIG_DISCOUNT("Giảm giá tốt", "Voucher mới có mức giảm vượt ngưỡng bạn chọn"),
}

data class NoticePrefs(
    val enabled: Set<NoticeGroup> = NoticeGroup.entries.toSet(),
    val expiringLeadHours: Int = 12,
    val bigDiscountFrom: Long = 100_000,
)

data class Notice(
    /** Chứa cả mốc giờ, nên khi nguồn dời giờ thì người dùng được nhắc lại theo giờ mới. */
    val key: String,
    val group: NoticeGroup,
    val fireAt: Long,
    /** Quá mốc này thì lời nhắc không còn ý nghĩa. */
    val validUntil: Long,
    val title: String,
    val text: String,
    val voucherId: String? = null,
)

/** Quyết định nhắc gì và lúc nào. Không phụ thuộc Android nên kiểm thử được bằng unit test. */
object NoticePlanner {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    fun plan(items: List<VoucherItem>, events: List<SaleEvent>, prefs: NoticePrefs, now: Long): List<Notice> = buildList {
        items.forEach { (voucher, wallet) ->
            val info = voucher.info
            if (info.unavailable) return@forEach
            val start = info.startAt
            if (NoticeGroup.UPCOMING in prefs.enabled && start != null && start > now) {
                add(
                    Notice(
                        "upcoming:${voucher.id}:$start", NoticeGroup.UPCOMING, start - 15 * MINUTE, start,
                        "Sắp phát hành: ${info.title}", "Mở lúc ${formatDateTime(start)}", voucher.id,
                    )
                )
            }
            val end = info.endAt
            if (NoticeGroup.EXPIRING in prefs.enabled && wallet != null && wallet.usedAt == null && end != null && end > now) {
                add(
                    Notice(
                        "expiring:${voucher.id}:$end", NoticeGroup.EXPIRING, end - prefs.expiringLeadHours * HOUR, end,
                        "Sắp hết hạn: ${info.title}", "Hết hạn lúc ${formatDateTime(end)}", voucher.id,
                    )
                )
            }
        }
        if (NoticeGroup.SALE in prefs.enabled) {
            events.filter { it.startAt > now }.forEach { event ->
                val note = if (event.estimated) " (lịch dự kiến)" else ""
                add(
                    Notice(
                        "sale:${event.id}:${event.startAt}", NoticeGroup.SALE, event.startAt - 30 * MINUTE, event.startAt,
                        "Sắp tới ${event.name}", "Bắt đầu lúc ${formatDateTime(event.startAt)}$note",
                    )
                )
            }
        }
    }.sortedBy { it.fireAt }

    fun due(plan: List<Notice>, sentKeys: Set<String>, now: Long): List<Notice> =
        plan.filter { it.fireAt <= now && now < it.validUntil && it.key !in sentKeys }

    fun nextFireAt(plan: List<Notice>, now: Long): Long? = plan.firstOrNull { it.fireAt > now }?.fireAt

    /** Lời nhắc sau khi đồng bộ nền thêm được voucher mới. */
    fun afterSync(added: List<Voucher>, prefs: NoticePrefs, now: Long): List<Notice> = buildList {
        val live = added.filter { it.statusAt(now) != VoucherStatus.EXPIRED && it.statusAt(now) != VoucherStatus.UNAVAILABLE }
        if (live.isEmpty()) return@buildList
        if (NoticeGroup.NEW in prefs.enabled) {
            add(
                Notice(
                    "new:$now", NoticeGroup.NEW, now, Long.MAX_VALUE, "Có ${live.size} voucher mới",
                    live.take(3).joinToString(" • ") { it.info.title }, live.singleOrNull()?.id,
                )
            )
        }
        val best = live.filter { (it.info.maxPotential ?: 0) >= prefs.bigDiscountFrom }.maxByOrNull { it.info.maxPotential ?: 0 }
        if (NoticeGroup.BIG_DISCOUNT in prefs.enabled && best != null) {
            add(
                Notice(
                    "big:${best.id}", NoticeGroup.BIG_DISCOUNT, now, Long.MAX_VALUE,
                    "Giảm tới ${formatMoney(best.info.maxPotential ?: 0)}", best.info.title, best.id,
                )
            )
        }
    }
}
