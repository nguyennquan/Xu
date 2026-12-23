package vn.nguyennquan.shopeevoucherhub.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import vn.nguyennquan.shopeevoucherhub.domain.ShopeeLink
import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo
import vn.nguyennquan.shopeevoucherhub.domain.formatDateTime
import vn.nguyennquan.shopeevoucherhub.domain.formatMoney

enum class OpenResult { SHOPEE_APP, BROWSER, FAILED }

/** Mở Shopee, sao chép, chia sẻ. App không tự lưu hay sử dụng voucher thay người dùng. */
object ShopeeActions {

    /** Mở link trong app Shopee; chưa cài hoặc app không nhận link thì mở bằng trình duyệt. */
    fun open(context: Context, link: String?): OpenResult {
        val target = link?.takeIf(ShopeeLink::isValid) ?: ShopeeLink.HOME
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(Intent(intent).setPackage(ShopeeLink.PACKAGE))
            OpenResult.SHOPEE_APP
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(intent)
                OpenResult.BROWSER
            } catch (_: ActivityNotFoundException) {
                OpenResult.FAILED
            }
        }
    }

    fun copyCode(context: Context, code: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mã voucher", code))
    }

    fun shareText(info: VoucherInfo): String = buildList {
        add(info.title)
        info.code?.let { add("Mã: $it") }
        info.minOrder?.let { add("Đơn tối thiểu: ${formatMoney(it)}") }
        info.maxDiscount?.let { add("Giảm tối đa: ${formatMoney(it)}") }
        info.endAt?.let { add("Hết hạn: ${formatDateTime(it)}") }
        info.link?.let(::add)
    }.joinToString("\n")

    fun share(context: Context, info: VoucherInfo) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(info))
        context.startActivity(Intent.createChooser(send, "Chia sẻ voucher").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
