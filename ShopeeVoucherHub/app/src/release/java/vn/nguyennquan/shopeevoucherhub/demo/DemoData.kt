package vn.nguyennquan.shopeevoucherhub.demo

import vn.nguyennquan.shopeevoucherhub.domain.VoucherInfo

/** Bản Release không chứa dữ liệu mẫu. */
object DemoData {
    const val AVAILABLE = false
    fun vouchers(@Suppress("UNUSED_PARAMETER") now: Long): List<VoucherInfo> = emptyList()
}
