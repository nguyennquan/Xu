package vn.nguyennquan.shopeevoucherhub

import android.app.Application
import android.content.Context
import androidx.work.Configuration

/** WorkManager được khởi tạo khi cần đến lần đầu, nên trình khởi tạo mặc định bị gỡ trong AndroidManifest.xml. */
class VoucherHubApp : Application(), Configuration.Provider {
    override val workManagerConfiguration = Configuration.Builder().build()

    /** Có thể thay bằng container kiểm thử trước lần dùng đầu tiên. */
    var container: AppContainer? = null
        get() = field ?: AppContainer(this).also { field = it }

    override fun onCreate() {
        super.onCreate()
        container!!.start()
    }
}

val Context.container: AppContainer get() = (applicationContext as VoucherHubApp).container!!
