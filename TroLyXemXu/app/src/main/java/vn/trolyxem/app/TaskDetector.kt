package vn.trolyxem.app

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer

/**
 * Nhận diện nhiệm vụ "Xem 10 phút để nhận xu" bằng cách so khớp chữ trên màn hình Shopee
 * với danh sách từ khóa (bỏ dấu, không phân biệt hoa thường).
 */
object TaskDetector {

    data class Snapshot(val timeMillis: Long, val texts: List<String>, val note: String)

    /** Lần đọc màn hình gần nhất – để người dùng xem app "nhìn thấy" chữ gì và chỉnh từ khóa. */
    @Volatile
    var lastSnapshot: Snapshot? = null
        private set

    private val DIACRITICS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    fun normalize(s: String): String =
        Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase()
            .replace(SPACES, " ")
            .trim()

    suspend fun detect(context: Context): DetectResult = withContext(Dispatchers.Default) {
        val service = ShopeeAccessibilityService.instance
            ?: return@withContext DetectResult.Unavailable(
                "chưa bật Trợ năng cho Trợ lý Xem Xu", DetectResult.Why.SERVICE_OFF
            )

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) {
            return@withContext DetectResult.Unavailable("màn hình đang tắt", DetectResult.Why.SCREEN_OFF)
        }

        val texts = service.readShopeeTexts()
            ?: run {
                lastSnapshot = Snapshot(System.currentTimeMillis(), emptyList(), "Shopee không hiển thị trên màn hình")
                return@withContext DetectResult.Unavailable(
                    "Shopee không hiển thị trên màn hình", DetectResult.Why.NOT_ON_SCREEN
                )
            }

        val keywords = Prefs.keywords(context).map { normalize(it) }.filter { it.isNotEmpty() }
        val result = match(texts, keywords)
        val note = when (result) {
            is DetectResult.Found -> "Thấy nhiệm vụ: \"${result.matched}\""
            else -> "Không thấy từ khóa nhiệm vụ"
        }
        lastSnapshot = Snapshot(System.currentTimeMillis(), texts, note)
        result
    }

    /** Tách riêng để dễ kiểm thử: khớp từng dòng chữ, rồi khớp cả chuỗi ghép (trường hợp chữ bị tách nhiều ô). */
    fun match(texts: List<String>, normalizedKeywords: List<String>): DetectResult {
        for (t in texts) {
            val n = normalize(t)
            if (normalizedKeywords.any { n.contains(it) }) return DetectResult.Found(t)
        }
        val joined = normalize(texts.joinToString(" "))
        normalizedKeywords.firstOrNull { joined.contains(it) }?.let { return DetectResult.Found(it) }
        return DetectResult.NotFound(texts.size)
    }
}
