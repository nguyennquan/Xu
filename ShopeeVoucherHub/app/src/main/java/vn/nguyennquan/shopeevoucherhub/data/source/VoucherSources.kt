package vn.nguyennquan.shopeevoucherhub.data.source

import vn.nguyennquan.shopeevoucherhub.domain.ParsedFile
import vn.nguyennquan.shopeevoucherhub.domain.SourceId
import vn.nguyennquan.shopeevoucherhub.domain.VoucherDraft
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFile
import vn.nguyennquan.shopeevoucherhub.domain.VoucherTextParser
import java.time.LocalDate

data class SourceConfig(val enabled: Boolean, val url: String? = null)

sealed interface FetchResult {
    data class Success(val file: ParsedFile, val sourceName: String) : FetchResult
    data class Failure(val message: String) : FetchResult
    data object NotConfigured : FetchResult
}

/** Mỗi nguồn là một adapter độc lập. Thêm nguồn mới: cài đặt một trong hai interface con và đăng ký ở AppContainer. */
sealed interface VoucherSource {
    val id: SourceId
    val summary: String
    val enabledByDefault: Boolean
}

/** Nguồn tải qua mạng, chạy khi người dùng bấm cập nhật hoặc khi đồng bộ nền. */
interface RemoteVoucherSource : VoucherSource {
    /** true: dữ liệu đi qua backend có quyền truy cập chính thức, nên được coi là nguồn đã xác nhận. */
    val confirmsVouchers: Boolean
    suspend fun fetch(config: SourceConfig): FetchResult
}

/** Nguồn do người dùng trực tiếp đưa dữ liệu vào. */
interface LocalVoucherSource : VoucherSource

/**
 * Đọc danh sách voucher qua HTTPS theo định dạng JSON của app. Ba nguồn mạng dùng chung cách tải,
 * chỉ khác nhau ở quyền hạn của nơi cung cấp. APK không chứa API key: khóa của Shopee hoặc đối tác nằm ở backend.
 */
abstract class FeedSource(private val client: FeedClient) : RemoteVoucherSource {
    override val enabledByDefault get() = false

    override suspend fun fetch(config: SourceConfig): FetchResult {
        val url = config.url?.takeIf(String::isNotBlank) ?: return FetchResult.NotConfigured
        return client.fetch(url)
    }
}

class OfficialShopeeSource(client: FeedClient) : FeedSource(client) {
    override val id = SourceId.OFFICIAL
    override val confirmsVouchers = true
    override val summary =
        "Cần backend riêng đã được Shopee cấp quyền Open Platform hoặc Affiliate Open API. Hiện chưa có backend nào được kết nối."
}

class AuthorizedPartnerSource(client: FeedClient) : FeedSource(client) {
    override val id = SourceId.PARTNER
    override val confirmsVouchers = true
    override val summary =
        "Cần backend riêng giữ access key của đối tác (ví dụ mạng affiliate). Hiện chưa có backend nào được kết nối."
}

class PublicPromotionSource(client: FeedClient) : FeedSource(client) {
    override val id = SourceId.PUBLIC
    override val confirmsVouchers = false
    override val summary =
        "File JSON công khai do bạn hoặc cộng đồng tự duy trì và cho phép dùng lại, ví dụ file raw trên GitHub."
}

class ManualVoucherSource : LocalVoucherSource {
    override val id = SourceId.MANUAL
    override val enabledByDefault = true
    override val summary = "Nhập tay, dán từ clipboard hoặc chia sẻ văn bản từ ứng dụng khác."

    fun read(text: String, today: LocalDate): List<VoucherDraft> = VoucherTextParser.parse(text, today)
}

class FileImportSource : LocalVoucherSource {
    override val id = SourceId.FILE
    override val enabledByDefault = true
    override val summary = "Nhập file JSON hoặc CSV từ bộ nhớ điện thoại."

    fun read(bytes: ByteArray, fileName: String): ParsedFile = VoucherFile.parse(bytes, fileName)
}
