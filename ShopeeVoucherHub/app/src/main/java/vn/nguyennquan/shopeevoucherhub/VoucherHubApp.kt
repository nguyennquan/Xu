package vn.nguyennquan.shopeevoucherhub

import android.app.Application
import android.content.Context

class VoucherHubApp : Application() {
    /** Có thể thay bằng container kiểm thử trước lần dùng đầu tiên. */
    var container: AppContainer? = null
        get() = field ?: AppContainer(this).also { field = it }

    override fun onCreate() {
        super.onCreate()
        container!!.start()
    }
}

val Context.container: AppContainer get() = (applicationContext as VoucherHubApp).container!!
