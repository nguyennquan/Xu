package vn.trolyxem.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvCountdown: TextView
    private lateinit var tvMessage: TextView
    private lateinit var tvTotal: TextView
    private lateinit var tvCompleted: TextView
    private lateinit var tvVideos: TextView
    private lateinit var btnStart: MaterialButton
    private lateinit var btnPause: MaterialButton
    private lateinit var btnResume: MaterialButton
    private lateinit var btnStop: MaterialButton
    private lateinit var btnClaimed: MaterialButton
    private lateinit var answerRow: LinearLayout
    private lateinit var tvAccessibility: TextView
    private lateinit var btnAccessibility: MaterialButton
    private lateinit var btnNotif: MaterialButton
    private lateinit var btnBattery: MaterialButton
    private lateinit var switchAutoPause: MaterialSwitch
    private lateinit var etKeywords: EditText

    /** true khi đang chờ người dùng trả lời hộp thoại quyền thông báo trước khi BẮT ĐẦU. */
    private var pendingStart = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshSetup()
            if (pendingStart) {
                pendingStart = false
                if (!granted) toast("Chưa cho phép thông báo: app vẫn chạy nhưng sẽ không nhắc bằng chuông.")
                checkAccessibilityThenStart()
            } else if (!granted) {
                openAppNotificationSettings()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Chừa chỗ cho thanh trạng thái / thanh điều hướng / bàn phím (Android 15 bật edge-to-edge).
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        Notifier(this).createChannels()
        bindViews()
        setupListeners()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SessionService.state.collect { render(it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSetup()
    }

    private fun bindViews() {
        tvStatus = findViewById(R.id.tvStatus)
        tvCountdown = findViewById(R.id.tvCountdown)
        tvMessage = findViewById(R.id.tvMessage)
        tvTotal = findViewById(R.id.tvTotal)
        tvCompleted = findViewById(R.id.tvCompleted)
        tvVideos = findViewById(R.id.tvVideos)
        btnStart = findViewById(R.id.btnStart)
        btnPause = findViewById(R.id.btnPause)
        btnResume = findViewById(R.id.btnResume)
        btnStop = findViewById(R.id.btnStop)
        btnClaimed = findViewById(R.id.btnClaimed)
        answerRow = findViewById(R.id.answerRow)
        tvAccessibility = findViewById(R.id.tvAccessibility)
        btnAccessibility = findViewById(R.id.btnAccessibility)
        btnNotif = findViewById(R.id.btnNotif)
        btnBattery = findViewById(R.id.btnBattery)
        switchAutoPause = findViewById(R.id.switchAutoPause)
        etKeywords = findViewById(R.id.etKeywords)
    }

    private fun setupListeners() {
        btnStart.setOnClickListener { onStartClicked() }
        btnPause.setOnClickListener { SessionService.send(this, SessionService.ACTION_PAUSE) }
        btnResume.setOnClickListener { SessionService.send(this, SessionService.ACTION_RESUME) }
        btnStop.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Dừng phiên?")
                .setMessage("Đồng hồ và trạng thái hiện tại sẽ kết thúc. Lần BẮT ĐẦU sau sẽ tính lại từ 60 phút Shopee Drama.")
                .setPositiveButton("Dừng") { _, _ -> SessionService.send(this, SessionService.ACTION_STOP) }
                .setNegativeButton("Hủy", null)
                .show()
        }
        btnClaimed.setOnClickListener {
            SessionService.send(this, SessionService.ACTION_CLAIMED)
            openShopee(showToast = false)
            toast("Đã ghi nhận. Đang mở lại Shopee để kiểm tra nhiệm vụ trên video hiện tại.")
        }
        findViewById<MaterialButton>(R.id.btnYes).setOnClickListener {
            SessionService.send(this, SessionService.ACTION_ANSWER_YES)
        }
        findViewById<MaterialButton>(R.id.btnNo).setOnClickListener {
            SessionService.send(this, SessionService.ACTION_ANSWER_NO)
        }

        btnAccessibility.setOnClickListener { showAccessibilityGuide() }
        btnNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings()
            }
        }
        btnBattery.setOnClickListener { requestIgnoreBatteryOptimizations() }

        switchAutoPause.isChecked = Prefs.autoPauseOnScreenOff(this)
        switchAutoPause.setOnCheckedChangeListener { _, checked ->
            Prefs.setAutoPauseOnScreenOff(this, checked)
        }

        etKeywords.setText(Prefs.keywords(this).joinToString("\n"))
        findViewById<MaterialButton>(R.id.btnSaveKeywords).setOnClickListener {
            Prefs.saveKeywords(this, etKeywords.text.toString())
            etKeywords.setText(Prefs.keywords(this).joinToString("\n"))
            toast("Đã lưu từ khóa.")
        }
        findViewById<MaterialButton>(R.id.btnResetKeywords).setOnClickListener {
            Prefs.resetKeywords(this)
            etKeywords.setText(Prefs.keywords(this).joinToString("\n"))
            toast("Đã khôi phục từ khóa mặc định.")
        }

        findViewById<MaterialButton>(R.id.btnCapture).setOnClickListener { captureShopeeTextLater() }
        findViewById<MaterialButton>(R.id.btnShowCapture).setOnClickListener { showLastCapture() }
    }

    // ---------------------------------------------------------------------
    // BẮT ĐẦU
    // ---------------------------------------------------------------------

    private fun onStartClicked() {
        if (!Notifier.canPostNotifications(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingStart = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        checkAccessibilityThenStart()
    }

    private fun checkAccessibilityThenStart() {
        if (ShopeeAccessibilityService.isEnabledInSettings(this)) {
            startSessionAndOpenShopee()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Chưa bật nhận diện tự động")
            .setMessage(
                "Không có Trợ năng, app vẫn đếm giờ đầy đủ nhưng sau mỗi 1 phút ở Shopee Video Live " +
                    "sẽ hỏi bạn \"Có nhiệm vụ / Không có\" thay vì tự đọc màn hình."
            )
            .setPositiveButton("Vẫn bắt đầu") { _, _ -> startSessionAndOpenShopee() }
            .setNeutralButton("Bật Trợ năng") { _, _ -> showAccessibilityGuide() }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun startSessionAndOpenShopee() {
        SessionService.send(this, SessionService.ACTION_START)
        openShopee(showToast = true)
    }

    private fun openShopee(showToast: Boolean) {
        val launch = packageManager.getLaunchIntentForPackage(Config.SHOPEE_PACKAGE)
        if (launch == null) {
            toast("Không tìm thấy ứng dụng Shopee (com.shopee.vn) trên máy. Hãy tự mở Shopee.")
            return
        }
        startActivity(launch)
        if (showToast) toast("Đã mở Shopee – hãy vào mục Shopee Drama.")
    }

    // ---------------------------------------------------------------------
    // Hiển thị trạng thái
    // ---------------------------------------------------------------------

    private fun render(s: SessionState) {
        tvStatus.text = when {
            s.paused && s.pausedByScreenOff -> "${s.phase.label}\n(TẠM DỪNG – màn hình tắt)"
            s.paused -> "${s.phase.label}\n(TẠM DỪNG)"
            else -> s.phase.label
        }
        val color = when {
            s.paused -> R.color.text_muted
            s.phase == Phase.TASK_RUNNING || s.phase == Phase.TASK_DONE -> R.color.ok_green
            s.phase == Phase.WAITING_CLAIM || s.awaitingAnswer -> R.color.warn_amber
            else -> R.color.brand_dark
        }
        tvStatus.setTextColor(ContextCompat.getColor(this, color))

        tvCountdown.text = when {
            s.hasTimer -> TimeFormat.mmss(s.remainingMs)
            s.phase == Phase.IDLE -> TimeFormat.mmss(Config.DRAMA_MS)
            else -> "--:--"
        }
        tvMessage.text = s.message
        tvTotal.text = "${getString(R.string.label_total)}: ${TimeFormat.hhmmss(s.totalActiveMs)}"
        tvCompleted.text = "${getString(R.string.label_completed)}: ${s.completedTasks}"
        tvVideos.text = "${getString(R.string.label_videos)}: ${s.videosChecked}"

        btnStart.isEnabled = !s.isActive
        btnPause.isEnabled = s.isActive && !s.paused
        btnResume.isEnabled = s.isActive && s.paused
        btnStop.isEnabled = s.isActive
        btnClaimed.visibility = if (s.phase == Phase.WAITING_CLAIM) View.VISIBLE else View.GONE
        answerRow.visibility = if (s.isActive && s.awaitingAnswer) View.VISIBLE else View.GONE
    }

    private fun refreshSetup() {
        val enabled = ShopeeAccessibilityService.isEnabledInSettings(this)
        val connected = ShopeeAccessibilityService.instance != null
        tvAccessibility.text = when {
            enabled && connected -> "✔ Nhận diện tự động (Trợ năng): ĐANG BẬT"
            enabled -> "⚠ Trợ năng đã bật nhưng chưa kết nối. Hãy tắt rồi bật lại trong Cài đặt."
            else -> "✖ Nhận diện tự động (Trợ năng): CHƯA BẬT – app sẽ hỏi bạn xác nhận thủ công."
        }
        tvAccessibility.setTextColor(
            ContextCompat.getColor(this, if (enabled && connected) R.color.ok_green else R.color.warn_amber)
        )

        btnNotif.visibility = if (Notifier.canPostNotifications(this)) View.GONE else View.VISIBLE

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val ignoring = pm.isIgnoringBatteryOptimizations(packageName)
        btnBattery.isEnabled = !ignoring
        btnBattery.text = if (ignoring) "✔ Đã tắt tối ưu pin cho app" else getString(R.string.btn_battery)
    }

    // ---------------------------------------------------------------------
    // Cài đặt hệ thống
    // ---------------------------------------------------------------------

    private fun showAccessibilityGuide() {
        AlertDialog.Builder(this)
            .setTitle("Bật Trợ năng (chỉ đọc màn hình Shopee)")
            .setMessage(
                "1. Bấm \"Mở cài đặt\" → tìm mục \"Ứng dụng đã cài đặt\" (hoặc \"Ứng dụng đã tải xuống\").\n" +
                    "2. Chọn \"${getString(R.string.accessibility_label)}\" → bật.\n\n" +
                    "Nếu công tắc bị mờ / báo \"Cài đặt bị hạn chế\" (Android 13 trở lên với app cài từ APK):\n" +
                    "• Vào Cài đặt → Ứng dụng → ${getString(R.string.app_name)} → menu ⋮ (góc trên) → " +
                    "\"Cho phép cài đặt bị hạn chế\", rồi quay lại bật.\n\n" +
                    "Dịch vụ này chỉ đọc chữ trong app Shopee, không bấm hay vuốt thay bạn."
            )
            .setPositiveButton("Mở cài đặt") { _, _ ->
                safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNeutralButton("Thông tin app") { _, _ ->
                safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun openAppNotificationSettings() {
        safeStart(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        )
    }

    @SuppressLint("BatteryLife") // app cài tay, không phát hành trên Google Play
    private fun requestIgnoreBatteryOptimizations() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (_: ActivityNotFoundException) {
            safeStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun safeStart(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast("Máy này không mở được màn hình cài đặt đó. Hãy vào Cài đặt thủ công.")
        }
    }

    // ---------------------------------------------------------------------
    // Công cụ hiệu chỉnh: xem app đọc được chữ gì trên màn hình Shopee
    // ---------------------------------------------------------------------

    private fun captureShopeeTextLater() {
        if (ShopeeAccessibilityService.instance == null) {
            toast("Hãy bật Trợ năng trước.")
            return
        }
        toast("Trong 5 giây, hãy để màn hình ở video Live cần kiểm tra.")
        openShopee(showToast = false)
        val appContext = applicationContext
        lifecycleScope.launch {
            delay(5_000L)
            val result = TaskDetector.detect(appContext)
            val count = TaskDetector.lastSnapshot?.texts?.size ?: 0
            val summary = when (result) {
                is DetectResult.Found -> "THẤY nhiệm vụ (\"${result.matched}\"). Đọc được $count dòng chữ."
                is DetectResult.NotFound -> "Không thấy từ khóa. Đọc được $count dòng chữ."
                is DetectResult.Unavailable -> "Không đọc được: ${result.reason}."
            }
            Notifier(appContext).alert("Đã chụp chữ màn hình Shopee", "$summary Mở app → \"Xem chữ đã chụp\".", openApp = true)
        }
    }

    private fun showLastCapture() {
        val snap = TaskDetector.lastSnapshot
        if (snap == null) {
            toast("Chưa có dữ liệu. Hãy dùng \"Chụp chữ Shopee sau 5 giây\" hoặc chạy phiên.")
            return
        }
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(snap.timeMillis))
        val body = if (snap.texts.isEmpty()) "(không có chữ nào)"
        else snap.texts.take(300).joinToString("\n") { "• $it" }
        AlertDialog.Builder(this)
            .setTitle("Lúc $time – ${snap.note}")
            .setMessage(body)
            .setPositiveButton("Đóng", null)
            .show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
