package vn.trolyxem.app

/** Các thông số cố định theo đúng quy trình người dùng yêu cầu. */
object Config {
    const val SHOPEE_PACKAGE = "com.shopee.vn"

    const val DRAMA_MS = 60 * 60_000L          // Giai đoạn 1: 60 phút Shopee Drama
    const val LIVE_CHECK_MS = 60_000L          // Giai đoạn 2: mỗi video Live theo dõi 1 phút
    const val TASK_MS = 10 * 60_000L           // Giai đoạn 3: nhiệm vụ xem 10 phút

    const val RECHECK_AFTER_CLAIM_DELAY_MS = 5_000L  // chờ giao diện Shopee cập nhật sau khi nhận xu
    const val MANUAL_RETRY_MS = 5_000L               // khi chưa đọc được màn hình: thử đọc lại mỗi 5 giây
    const val TASK_MONITOR_INTERVAL_MS = 30_000L     // trong lúc làm nhiệm vụ: xem lại màn hình mỗi 30 giây

    val DEFAULT_KEYWORDS = listOf(
        "xem 10 phút",
        "10 phút để nhận xu",
        "10 phút nhận xu"
    )
}

/** Trạng thái hiển thị (nhãn tiếng Việt đúng như yêu cầu giao diện). */
enum class Phase(val label: String) {
    IDLE("Chưa bắt đầu"),
    DRAMA("Đang xem Shopee Drama"),
    LIVE_SCAN("Đang xem Shopee Video Live"),
    TASK_RUNNING("Đang thực hiện nhiệm vụ 10 phút"),
    WAITING_CLAIM("Đang chờ nhận xu"),
    TASK_DONE("Đã hoàn thành nhiệm vụ"),
    STOPPED("Đã dừng")
}

/** Ảnh chụp trạng thái phiên, được SessionService phát ra mỗi giây cho giao diện. */
data class SessionState(
    val phase: Phase = Phase.IDLE,
    val paused: Boolean = false,
    val pausedByScreenOff: Boolean = false,
    val hasTimer: Boolean = false,
    val remainingMs: Long = 0L,
    val totalActiveMs: Long = 0L,
    val completedTasks: Int = 0,
    val videosChecked: Int = 0,
    val awaitingAnswer: Boolean = false,
    val message: String = "Bấm BẮT ĐẦU, sau đó mở mục Shopee Drama trong ứng dụng Shopee."
) {
    val isActive: Boolean get() = phase != Phase.IDLE && phase != Phase.STOPPED
}

/** Kết quả một lần đọc màn hình Shopee. */
sealed class DetectResult {
    /** Thấy chữ nhiệm vụ; [matched] là dòng chữ khớp. */
    data class Found(val matched: String) : DetectResult()

    /** Đọc được màn hình Shopee nhưng không thấy chữ nhiệm vụ. */
    data class NotFound(val textCount: Int) : DetectResult()

    /** Không đọc được màn hình; [why] cho biết nguyên nhân để xử lý phù hợp. */
    data class Unavailable(val reason: String, val why: Why) : DetectResult()

    enum class Why { SERVICE_OFF, SCREEN_OFF, NOT_ON_SCREEN }
}

object TimeFormat {
    /** 60:00 – dùng cho đồng hồ đếm ngược. */
    fun mmss(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) + 999L) / 1000L   // làm tròn lên để không hiện 00:00 quá sớm
        return "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }

    /** 01:05:09 – dùng cho tổng thời gian hoạt động. */
    fun hhmmss(ms: Long): String {
        val totalSec = ms.coerceAtLeast(0L) / 1000L
        return "%02d:%02d:%02d".format(totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)
    }
}
