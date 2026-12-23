package vn.nguyennquan.shopeevoucherhub.domain

import java.net.URI

/**
 * Chỉ chấp nhận link https thuộc tên miền Shopee Việt Nam. Dữ liệu nhập từ ngoài có thể chứa link giả mạo,
 * nên link lạ bị loại ngay khi nhập thay vì để người dùng bấm nhầm.
 */
object ShopeeLink {
    const val PACKAGE = "com.shopee.vn"
    const val HOME = "https://shopee.vn/"

    private val HOSTS = setOf("shopee.vn", "shp.ee")
    private val URL = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)

    fun isValid(link: String): Boolean {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
            HOSTS.any { host == it || host.endsWith(".$it") }
    }

    fun findIn(text: String): List<String> =
        URL.findAll(text).map { it.value.trimEnd('.', ',', ')', ';', '!', '?') }.toList()

    fun stripFrom(text: String): String = URL.replace(text, " ")
}
