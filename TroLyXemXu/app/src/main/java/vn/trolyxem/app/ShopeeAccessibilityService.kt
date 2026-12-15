package vn.trolyxem.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Dịch vụ Trợ năng CHỈ ĐỌC.
 *
 * - Chỉ nhận sự kiện từ com.shopee.vn (khai báo trong accessibility_service_config.xml).
 * - Không xử lý gì trong onAccessibilityEvent; chỉ đọc màn hình khi SessionService yêu cầu
 *   (mỗi 1 phút ở giai đoạn Live, mỗi 30 giây trong lúc làm nhiệm vụ).
 * - Không gọi performAction / dispatchGesture: không bấm, không vuốt, không nhận xu hộ.
 * - Không lưu chữ đọc được ra file, không gửi ra mạng (app không có quyền INTERNET).
 */
class ShopeeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Cố ý để trống: app không theo dõi liên tục, chỉ đọc khi cần.
    }

    override fun onInterrupt() {
        // Không có phản hồi (giọng nói/rung) nào cần ngắt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /**
     * Đọc chữ (text + contentDescription) của mọi cửa sổ Shopee đang hiển thị.
     * Trả về null nếu không có cửa sổ Shopee nào trên màn hình.
     */
    fun readShopeeTexts(maxNodes: Int = 4000): List<String>? {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            for (window in windows) {
                val root = window.root ?: continue
                if (root.packageName?.toString() == Config.SHOPEE_PACKAGE) roots.add(root)
            }
        } catch (_: Exception) {
            // Một số máy có thể ném lỗi khi cửa sổ vừa đóng; thử cách dự phòng bên dưới.
        }
        if (roots.isEmpty()) {
            val active = try { rootInActiveWindow } catch (_: Exception) { null }
            if (active != null && active.packageName?.toString() == Config.SHOPEE_PACKAGE) {
                roots.add(active)
            }
        }
        if (roots.isEmpty()) return null

        val texts = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        roots.forEach { queue.addLast(it) }
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            try {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it) }
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it) }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.addLast(it) }
                }
            } catch (_: Exception) {
                // Nút có thể biến mất khi giao diện Live thay đổi liên tục; bỏ qua nút đó.
            }
        }
        return texts.toList()
    }

    companion object {
        @Volatile
        var instance: ShopeeAccessibilityService? = null
            private set

        /** Kiểm tra người dùng đã bật dịch vụ trong Cài đặt > Trợ năng hay chưa. */
        fun isEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, ShopeeAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
