package vn.nguyennquan.shopeevoucherhub.share

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFile
import vn.nguyennquan.shopeevoucherhub.domain.VoucherFileException
import java.io.IOException

/** Nội dung ứng dụng khác chia sẻ vào app. */
sealed interface IncomingContent {
    data class Text(val text: String) : IncomingContent
    data class File(val uri: Uri) : IncomingContent

    companion object {
        fun from(intent: Intent?): IncomingContent? {
            if (intent?.action != Intent.ACTION_SEND) return null
            // Chỉ nhận content://. Link file:// có thể trỏ vào vùng riêng của chính app này.
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.takeIf { it.scheme == "content" }?.let { return File(it) }
            return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf(String::isNotBlank)?.let(::Text)
        }
    }
}

fun readClipboard(context: Context): String? =
    context.getSystemService(ClipboardManager::class.java).primaryClip
        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf(String::isNotBlank)

class FileContent(val name: String, val bytes: ByteArray)

suspend fun readFile(context: Context, uri: Uri): FileContent = withContext(Dispatchers.IO) {
    try {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            // Đọc dư một byte để phát hiện file quá lớn mà không nạp hết vào bộ nhớ.
            val limit = VoucherFile.MAX_BYTES + 1
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(64 * 1024)
            while (buffer.size() < limit) {
                val read = input.read(chunk, 0, minOf(chunk.size, limit - buffer.size()))
                if (read < 0) break
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        } ?: throw VoucherFileException("Không mở được file")
        FileContent(name, bytes)
    } catch (_: IOException) {
        throw VoucherFileException("Không đọc được file")
    } catch (_: SecurityException) {
        throw VoucherFileException("Ứng dụng không có quyền đọc file này")
    }
}
