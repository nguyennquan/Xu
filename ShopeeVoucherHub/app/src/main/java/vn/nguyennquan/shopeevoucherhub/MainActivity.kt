package vn.nguyennquan.shopeevoucherhub

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.nguyennquan.shopeevoucherhub.data.prefs.AppSettings
import vn.nguyennquan.shopeevoucherhub.share.IncomingContent
import vn.nguyennquan.shopeevoucherhub.ui.HubRoot
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.theme.HubTheme
import vn.nguyennquan.shopeevoucherhub.ui.theme.isDark

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Xoay màn hình tạo lại Activity với intent cũ; không xử lý lại nội dung đã nhận.
        if (savedInstanceState == null) receive(intent)
        setContent {
            val settings by container.prefs.settings.collectAsStateWithLifecycle(AppSettings())
            val dark = settings.theme.isDark()
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            CompositionLocalProvider(LocalContainer provides container) {
                HubTheme(dark) { HubRoot() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        IncomingContent.from(intent)?.let { container.pendingImport.value = it }
        intent?.getStringExtra(EXTRA_VOUCHER_ID)?.let { container.pendingVoucherId.value = it }
    }

    companion object {
        const val EXTRA_VOUCHER_ID = "voucher_id"
    }
}
