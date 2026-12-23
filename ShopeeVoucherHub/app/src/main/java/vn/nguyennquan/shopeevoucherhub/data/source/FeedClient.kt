package vn.nguyennquan.shopeevoucherhub.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFile
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFileException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Tải feed JSON. Không gửi cookie, tài khoản hay thông tin thiết bị. */
class FeedClient(cacheDir: File?, private val requireHttps: Boolean = true) {
    private val client = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false) // không cho chuyển hướng từ https xuống http
        .apply { cacheDir?.let { cache(Cache(File(it, "feed"), 10L * 1024 * 1024)) } }
        .build()

    suspend fun fetch(url: String): FetchResult {
        val httpUrl = url.trim().toHttpUrlOrNull() ?: return FetchResult.Failure("Địa chỉ không hợp lệ")
        if (requireHttps && !httpUrl.isHttps) return FetchResult.Failure("Địa chỉ phải bắt đầu bằng https://")
        val request = Request.Builder().url(httpUrl).header("Accept", "application/json").build()
        return runInterruptible(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use FetchResult.Failure("Máy chủ trả về lỗi HTTP ${response.code}")
                    val source = response.body?.source() ?: return@use FetchResult.Failure("Máy chủ không trả về dữ liệu")
                    if (source.request(VoucherFile.MAX_BYTES + 1L)) return@use FetchResult.Failure("Dữ liệu lớn hơn 5 MB")
                    FetchResult.Success(VoucherFile.parse(source.readByteArray(), "feed.json"), httpUrl.host)
                }
            } catch (e: VoucherFileException) {
                FetchResult.Failure(e.message.orEmpty())
            } catch (_: IOException) {
                FetchResult.Failure("Không kết nối được. Kiểm tra mạng rồi thử lại.")
            }
        }
    }
}
