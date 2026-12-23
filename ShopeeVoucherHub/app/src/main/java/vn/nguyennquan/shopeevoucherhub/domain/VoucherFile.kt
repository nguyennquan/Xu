package vn.nguyennquan.shopeevoucherhub.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

data class ParsedFile(
    val drafts: List<VoucherDraft>,
    /** Lỗi theo từng dòng hoặc phần tử; các dòng còn lại vẫn được nhận. */
    val errors: List<String>,
    /** Nguồn khẳng định đây là danh sách đầy đủ, nên voucher vắng mặt nghĩa là đã bị gỡ. */
    val complete: Boolean = false,
)

class VoucherFileException(message: String) : Exception(message)

/** Đọc và ghi định dạng JSON/CSV của ứng dụng. Mô tả từng trường nằm trong DATA_SOURCES.md. */
object VoucherFile {
    const val MAX_BYTES = 5 * 1024 * 1024
    const val MAX_ROWS = 5_000

    fun parse(bytes: ByteArray, fileName: String): ParsedFile {
        if (bytes.size > MAX_BYTES) throw VoucherFileException("File lớn hơn 5 MB")
        val text = decodeUtf8(bytes)
        val looksJson = text.trimStart().firstOrNull().let { it == '{' || it == '[' }
        return if (looksJson || fileName.endsWith(".json", ignoreCase = true)) parseJson(text) else parseCsv(text)
    }

    private fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw VoucherFileException("File không dùng bảng mã UTF-8. Trong Excel, chọn Save As › CSV UTF-8.")
    }

    // ----- JSON -----

    fun parseJson(text: String): ParsedFile {
        val root = try {
            Json.parseToJsonElement(text)
        } catch (_: Exception) {
            throw VoucherFileException("File JSON sai cú pháp")
        }
        val array = root as? JsonArray ?: (root as? JsonObject)?.get("vouchers") as? JsonArray
            ?: throw VoucherFileException("JSON phải là một danh sách hoặc có trường \"vouchers\"")
        val rows = array.map { element ->
            (element as? JsonObject)?.mapNotNull { (key, value) -> scalar(value)?.let { key.lowercase() to it } }?.toMap()
        }
        val complete = ((root as? JsonObject)?.get("complete") as? JsonPrimitive)?.booleanOrNull == true
        return collect(rows, "Phần tử", 1).copy(complete = complete)
    }

    private fun scalar(value: JsonElement): String? =
        if (value is JsonNull) null else (value as? JsonPrimitive)?.contentOrNull

    fun toJson(vouchers: List<Voucher>): String {
        val array = buildJsonArray {
            vouchers.forEach { voucher ->
                val info = voucher.info
                add(buildJsonObject {
                    put("id", info.externalId ?: voucher.id)
                    put("title", info.title)
                    info.code?.let { put("code", it) }
                    put("category", info.category.name)
                    put("discountType", info.discountType.name)
                    info.discountPercent?.let { put("discountPercent", it) }
                    info.discountAmount?.let { put("discountAmount", it) }
                    info.maxDiscount?.let { put("maxDiscount", it) }
                    info.minOrder?.let { put("minOrder", it) }
                    info.startAt?.let { put("startAt", iso(it)) }
                    info.endAt?.let { put("endAt", iso(it)) }
                    info.conditions?.let { put("conditions", it) }
                    info.industry?.let { put("industry", it) }
                    info.shopName?.let { put("shop", it) }
                    info.link?.let { put("link", it) }
                    if (info.unavailable) put("unavailable", true)
                })
            }
        }
        return Json { prettyPrint = true }.encodeToString(
            JsonElement.serializer(),
            JsonObject(mapOf("version" to JsonPrimitive(1), "vouchers" to array)),
        )
    }

    private fun iso(millis: Long) = millis.toVnDateTime().atZone(VN_ZONE).toOffsetDateTime().toString()

    // ----- CSV -----

    fun parseCsv(text: String): ParsedFile {
        val firstLine = text.lineSequence().firstOrNull().orEmpty()
        // Excel bản tiếng Việt thường xuất CSV phân cách bằng dấu chấm phẩy.
        val delimiter = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
        val table = splitCsv(text, delimiter)
        val header = table.firstOrNull()?.map { it.trim().lowercase() }.orEmpty()
        if ("title" !in header && "code" !in header) {
            throw VoucherFileException("Dòng đầu của CSV phải là tên cột, có ít nhất cột title hoặc code")
        }
        val rows = table.drop(1).map { cells ->
            header.zip(cells).mapNotNull { (key, cell) -> cell.trim().ifEmpty { null }?.let { key to it } }.toMap()
        }
        return collect(rows, "Dòng", 2)
    }

    internal fun splitCsv(text: String, delimiter: Char): List<List<String>> {
        val table = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endRow() {
            row += cell.toString()
            cell.clear()
            if (row.any(String::isNotBlank)) table += row
            row = mutableListOf()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isBlank()) -> { if (!quoted) cell.clear(); quoted = !quoted }
                quoted -> cell.append(c)
                c == delimiter -> { row += cell.toString(); cell.clear() }
                c == '\n' -> endRow()
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (quoted) throw VoucherFileException("CSV có dấu ngoặc kép chưa đóng")
        endRow()
        return table
    }

    // ----- Phần dùng chung -----

    private fun collect(rows: List<Map<String, String>?>, unit: String, firstNumber: Int): ParsedFile {
        if (rows.size > MAX_ROWS) throw VoucherFileException("Mỗi lần nhập tối đa $MAX_ROWS voucher")
        val drafts = mutableListOf<VoucherDraft>()
        val errors = mutableListOf<String>()
        rows.forEachIndexed { index, row ->
            try {
                drafts += toDraft(row ?: throw VoucherFileException("không phải một đối tượng JSON"))
            } catch (e: VoucherFileException) {
                errors += "$unit ${index + firstNumber}: ${e.message}"
            }
        }
        return ParsedFile(drafts, errors)
    }

    private fun toDraft(row: Map<String, String>): VoucherDraft {
        val warnings = mutableListOf<String>()
        val code = row["code"]?.trim()?.uppercase()?.ifEmpty { null }
        val title = row["title"]?.trim()?.ifEmpty { null } ?: code?.let { "Voucher $it" } ?: fail("thiếu title và code")
        val percent = row["discountpercent"]?.let { raw ->
            raw.trim().removeSuffix("%").trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 100 }
                ?: fail("discountPercent \"$raw\" phải từ 1 đến 100")
        }
        val amount = money(row, "discountamount", "discountAmount")
        val category = row["category"]?.let { raw -> findEnum<VoucherCategory>(raw) { it.label } ?: fail("category \"$raw\" không hợp lệ") }
            ?: VoucherCategory.SHOPEE
        val type = row["discounttype"]?.let { raw -> findEnum<DiscountType>(raw) { it.label } ?: fail("discountType \"$raw\" không hợp lệ") }
            ?: when {
                category.isFreeship -> DiscountType.FREESHIP
                percent != null -> DiscountType.PERCENT
                amount != null -> DiscountType.FIXED
                else -> DiscountType.OTHER
            }
        val startAt = row["startat"]?.let { dateTime(it, endOfDay = false) ?: fail("startAt \"$it\" sai định dạng ngày") }
        val endAt = row["endat"]?.let { dateTime(it, endOfDay = true) ?: fail("endAt \"$it\" sai định dạng ngày") }
        if (startAt != null && endAt != null && startAt >= endAt) fail("startAt phải trước endAt")
        val link = row["link"]?.trim()?.takeIf { raw ->
            ShopeeLink.isValid(raw).also { valid -> if (!valid) warnings += "Bỏ qua link không thuộc Shopee Việt Nam" }
        }
        return VoucherDraft(
            VoucherInfo(
                title = title.take(200),
                code = code?.take(40),
                category = category,
                discountType = type,
                discountPercent = percent,
                discountAmount = amount,
                maxDiscount = money(row, "maxdiscount", "maxDiscount"),
                minOrder = money(row, "minorder", "minOrder"),
                startAt = startAt,
                endAt = endAt,
                conditions = row["conditions"]?.trim()?.take(2000)?.ifEmpty { null },
                industry = row["industry"]?.trim()?.take(100)?.ifEmpty { null },
                shopName = row["shop"]?.trim()?.take(100)?.ifEmpty { null },
                link = link,
                externalId = row["id"]?.trim()?.take(100)?.ifEmpty { null },
                unavailable = row["unavailable"]?.trim()?.lowercase() in setOf("true", "1"),
            ),
            warnings,
        )
    }

    private fun fail(message: String): Nothing = throw VoucherFileException(message)

    private fun money(row: Map<String, String>, key: String, label: String): Long? = row[key]?.let { raw ->
        // Trong file có cấu trúc, số nguyên trần luôn là đồng nên không mơ hồ như văn bản tự do.
        (raw.trim().toLongOrNull() ?: raw.trim().removeSuffix(".0").toLongOrNull() ?: parseMoney(raw))?.takeIf { it >= 0 }
            ?: fail("$label \"$raw\" không phải số tiền")
    }

    private inline fun <reified T : Enum<T>> findEnum(raw: String, label: (T) -> String): T? =
        enumValues<T>().firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) || fold(label(it)) == fold(raw.trim()) }

    private val LOCAL_FORMATS = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "d/M/yyyy HH:mm:ss", "d/M/yyyy H:mm")
        .map(DateTimeFormatter::ofPattern)
    private val DATE_FORMATS = listOf("yyyy-MM-dd", "d/M/yyyy").map(DateTimeFormatter::ofPattern)

    /** Nhận ISO-8601 có múi giờ, hoặc giờ Việt Nam không ghi múi giờ. Chỉ có ngày thì lấy đầu ngày hoặc cuối ngày. */
    fun dateTime(raw: String, endOfDay: Boolean): Long? {
        val text = raw.trim()
        runCatching { return OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(text).toVnMillis() }
        LOCAL_FORMATS.forEach { format -> runCatching { return LocalDateTime.parse(text, format).toVnMillis() } }
        DATE_FORMATS.forEach { format ->
            runCatching { return LocalDate.parse(text, format).let { if (endOfDay) it.endOfDayVn() else it.startOfDayVn() } }
        }
        return null
    }
}
