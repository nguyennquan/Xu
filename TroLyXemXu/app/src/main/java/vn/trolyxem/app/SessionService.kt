package vn.trolyxem.app

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service giữ toàn bộ quy trình:
 *
 *  DRAMA (60 phút) ──► LIVE_SCAN (1 phút/video) ──kiểm tra──┬─ có nhiệm vụ ──► TASK_RUNNING (10 phút)
 *                          ▲                                 │                        │
 *                          └──── không có: nhắc vuốt video ◄─┘                        ▼
 *                          ▲                                                   WAITING_CLAIM
 *                          │                                              (bạn tự bấm nhận xu,
 *                          │                                               rồi bấm "ĐÃ NHẬN XU")
 *                          │                                                         ▼
 *                          └──── nhiệm vụ không còn ◄── kiểm tra lại ◄──────── TASK_DONE
 *                                                       └─ vẫn còn ──► TASK_RUNNING (chu kỳ mới)
 *
 * Nếu không tự đọc được màn hình (chưa bật Trợ năng / đang ở ngoài Shopee) thì hỏi bạn
 * "Có nhiệm vụ / Không có", đồng thời cứ 5 giây thử đọc lại.
 *
 * Mọi hàm thay đổi trạng thái đều chạy trên main thread (onStartCommand + coroutine Dispatchers.Main),
 * nên không có tranh chấp dữ liệu giữa các luồng.
 */
class SessionService : Service() {

    companion object {
        const val ACTION_START = "vn.trolyxem.app.action.START"
        const val ACTION_PAUSE = "vn.trolyxem.app.action.PAUSE"
        const val ACTION_RESUME = "vn.trolyxem.app.action.RESUME"
        const val ACTION_STOP = "vn.trolyxem.app.action.STOP"
        const val ACTION_CLAIMED = "vn.trolyxem.app.action.CLAIMED"
        const val ACTION_ANSWER_YES = "vn.trolyxem.app.action.ANSWER_YES"
        const val ACTION_ANSWER_NO = "vn.trolyxem.app.action.ANSWER_NO"

        private val _state = MutableStateFlow(SessionState())
        val state: StateFlow<SessionState> = _state.asStateFlow()

        fun send(context: Context, action: String) {
            val intent = Intent(context, SessionService::class.java).setAction(action)
            if (action == ACTION_START) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private lateinit var notifier: Notifier
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickJob: Job? = null
    private var helperJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var receiverRegistered = false

    // ---------- Trạng thái nội bộ ----------
    private var phase = Phase.IDLE
    private var paused = false
    private var pausedByScreenOff = false
    private var timerActive = false
    private var phaseDurationMs = 0L
    private var phaseElapsedMs = 0L
    private var totalActiveMs = 0L
    private var lastTickAt = 0L
    private var completedTasks = 0
    private var videosChecked = 0
    private var awaitingAnswer = false
    private var pendingAfterClaim = false
    private var warnedLeftShopee = false
    private var message = ""
    private var lastNotificationKey = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifier = Notifier(this)
        notifier.createChannels()
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startSession()
            ACTION_PAUSE -> pause(byScreenOff = false)
            ACTION_RESUME -> resume()
            ACTION_STOP -> stopSession()
            ACTION_CLAIMED -> confirmClaimed()
            ACTION_ANSWER_YES -> answer(true)
            ACTION_ANSWER_NO -> answer(false)
        }
        // Service bị gọi khi không có phiên (vd. bấm nút trên thông báo cũ): tự tắt.
        if (!isSessionActive()) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (isSessionActive()) {
            // Bị hệ thống dừng ngoài ý muốn: lưu lại kết quả để giao diện hiển thị.
            advanceClock()
            phase = Phase.STOPPED
            timerActive = false
            awaitingAnswer = false
            message = "Phiên đã bị dừng (hệ thống đóng ứng dụng). Tổng thời gian ${TimeFormat.hhmmss(totalActiveMs)}, " +
                "hoàn thành $completedTasks nhiệm vụ. Hãy tắt tối ưu pin cho app rồi BẮT ĐẦU lại."
            _state.value = snapshot()
            notifier.cancelAll()
        }
        scope.cancel()
        releaseWakeLock()
        if (receiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    // =====================================================================
    // Đồng hồ
    // =====================================================================

    private fun isSessionActive() = phase != Phase.IDLE && phase != Phase.STOPPED

    /**
     * Cộng dồn thời gian đã trôi qua kể từ lần gọi trước (dùng elapsedRealtime nên vẫn đúng
     * kể cả khi CPU ngủ hoặc vòng lặp bị trễ). Luôn gọi trước khi đổi trạng thái.
     */
    private fun advanceClock() {
        val now = SystemClock.elapsedRealtime()
        val delta = (now - lastTickAt).coerceAtLeast(0L)
        lastTickAt = now
        if (isSessionActive() && !paused) {
            totalActiveMs += delta
            if (timerActive) {
                phaseElapsedMs = (phaseElapsedMs + delta).coerceAtMost(phaseDurationMs)
            }
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        lastTickAt = SystemClock.elapsedRealtime()
        tickJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                advanceClock()
                if (timerActive && !paused && phaseElapsedMs >= phaseDurationMs) {
                    timerActive = false
                    onPhaseTimeout()
                }
                publish()
            }
        }
    }

    private fun snapshot() = SessionState(
        phase = phase,
        paused = paused,
        pausedByScreenOff = pausedByScreenOff,
        hasTimer = timerActive,
        remainingMs = if (timerActive) (phaseDurationMs - phaseElapsedMs).coerceAtLeast(0L) else 0L,
        totalActiveMs = totalActiveMs,
        completedTasks = completedTasks,
        videosChecked = videosChecked,
        awaitingAnswer = awaitingAnswer,
        message = message
    )

    /** Đẩy trạng thái cho giao diện; chỉ vẽ lại thông báo khi có thay đổi đáng kể. */
    private fun publish() {
        val s = snapshot()
        _state.value = s
        if (!isSessionActive()) return
        val key = listOf(s.phase, s.paused, s.awaitingAnswer, s.hasTimer, s.message, s.completedTasks).joinToString("|")
        if (key != lastNotificationKey) {
            lastNotificationKey = key
            notifier.updateOngoing(s)
        }
    }

    private fun enterPhase(newPhase: Phase, durationMs: Long, msg: String) {
        advanceClock()
        helperJob?.cancel()
        helperJob = null
        phase = newPhase
        phaseDurationMs = durationMs
        phaseElapsedMs = 0L
        timerActive = durationMs > 0L
        awaitingAnswer = false
        message = msg
        publish()
    }

    // =====================================================================
    // Điều khiển phiên: BẮT ĐẦU / TẠM DỪNG / TIẾP TỤC / DỪNG
    // =====================================================================

    private fun startSession() {
        // Bắt buộc gọi startForeground mỗi lần nhận ACTION_START (được gửi bằng startForegroundService).
        if (!goForeground()) {
            stopSelf()
            return
        }
        if (isSessionActive()) return  // đang chạy rồi thì bỏ qua

        paused = false
        pausedByScreenOff = false
        totalActiveMs = 0L
        completedTasks = 0
        videosChecked = 0
        warnedLeftShopee = false
        lastNotificationKey = ""
        lastTickAt = SystemClock.elapsedRealtime()
        acquireWakeLock()
        enterPhase(
            Phase.DRAMA, Config.DRAMA_MS,
            "Hãy mở mục Shopee Drama và xem liên tục. Hết 60 phút app sẽ báo để chuyển sang Shopee Video Live."
        )
        startTicker()
    }

    private fun goForeground(): Boolean = try {
        val n = notifier.buildOngoing(snapshot())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(Notifier.ID_ONGOING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifier.ID_ONGOING, n)
        }
        true
    } catch (e: Exception) {
        message = "Không khởi động được dịch vụ nền: ${e.message}"
        _state.value = snapshot()
        false
    }

    private fun pause(byScreenOff: Boolean) {
        if (!isSessionActive() || paused) return
        advanceClock()
        paused = true
        pausedByScreenOff = byScreenOff
        releaseWakeLock()
        publish()
    }

    private fun resume() {
        if (!isSessionActive() || !paused) return
        advanceClock() // chỉ cập nhật mốc thời gian; lúc tạm dừng không cộng giờ
        paused = false
        pausedByScreenOff = false
        acquireWakeLock()
        publish()
    }

    private fun stopSession() {
        if (!isSessionActive()) {
            stopSelf()
            return
        }
        advanceClock()
        tickJob?.cancel()
        helperJob?.cancel()
        phase = Phase.STOPPED
        paused = false
        pausedByScreenOff = false
        timerActive = false
        awaitingAnswer = false
        message = "Đã dừng phiên. Tổng thời gian hoạt động ${TimeFormat.hhmmss(totalActiveMs)}, " +
            "hoàn thành $completedTasks nhiệm vụ, đã kiểm tra $videosChecked video Live."
        _state.value = snapshot()
        releaseWakeLock()
        notifier.cancelAll()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // =====================================================================
    // Chuyển giai đoạn
    // =====================================================================

    private fun onPhaseTimeout() {
        when (phase) {
            Phase.DRAMA -> {
                notifier.alert(
                    "Hoàn thành giai đoạn Shopee Drama",
                    "Đã đủ 60 phút Shopee Drama. Hãy mở Shopee Video Live. Sau mỗi 1 phút app sẽ kiểm tra nhiệm vụ \"Xem 10 phút để nhận xu\"."
                )
                enterPhase(
                    Phase.LIVE_SCAN, Config.LIVE_CHECK_MS,
                    "Đã xong 60 phút Drama. Hãy mở Shopee Video Live và xem video hiện tại; sau 1 phút app sẽ kiểm tra nhiệm vụ."
                )
            }
            Phase.LIVE_SCAN -> checkLiveVideo(afterClaim = false)
            Phase.TASK_RUNNING -> enterWaitingClaim()
            else -> Unit
        }
    }

    /** Đọc màn hình Shopee để tìm nhiệm vụ trên video hiện tại. */
    private fun checkLiveVideo(afterClaim: Boolean) {
        helperJob?.cancel()
        message = if (afterClaim) "Đang kiểm tra lại nhiệm vụ trên video hiện tại..."
        else "Đang kiểm tra nhiệm vụ trên video Live hiện tại..."
        publish()
        helperJob = scope.launch {
            val result = TaskDetector.detect(this@SessionService)
            handleDetection(result, afterClaim)
        }
    }

    private fun handleDetection(result: DetectResult, afterClaim: Boolean) {
        when (result) {
            is DetectResult.Found -> {
                if (!afterClaim) videosChecked++
                startTask(again = afterClaim)
            }
            is DetectResult.NotFound -> {
                if (!afterClaim) videosChecked++
                goNextVideo(afterClaim)
            }
            is DetectResult.Unavailable -> askUser(result.reason, afterClaim)
        }
    }

    private fun goNextVideo(afterClaim: Boolean) {
        val text = if (afterClaim) {
            "Nhiệm vụ 10 phút không còn trên video này. Hãy vuốt sang video Live tiếp theo."
        } else {
            "Video Live này không có nhiệm vụ \"Xem 10 phút để nhận xu\". Hãy vuốt sang video Live tiếp theo."
        }
        notifier.alert("Chuyển sang video Live tiếp theo", text)
        enterPhase(Phase.LIVE_SCAN, Config.LIVE_CHECK_MS, "$text App theo dõi video mới trong 1 phút rồi kiểm tra.")
    }

    /** Không tự đọc được màn hình: hỏi người dùng, đồng thời thử đọc lại định kỳ. */
    private fun askUser(reason: String, afterClaim: Boolean) {
        advanceClock()
        helperJob?.cancel()
        awaitingAnswer = true
        pendingAfterClaim = afterClaim
        timerActive = false
        message = "Chưa tự đọc được màn hình ($reason). Video Live hiện tại CÓ nhiệm vụ \"Xem 10 phút để nhận xu\" không? " +
            "Hãy trả lời, hoặc quay lại màn hình Shopee để app tự kiểm tra."
        notifier.alert("Cần bạn xác nhận nhiệm vụ", message, withAnswerActions = true)
        publish()
        helperJob = scope.launch {
            while (isActive) {
                delay(Config.MANUAL_RETRY_MS)
                if (paused || !awaitingAnswer) continue
                val r = TaskDetector.detect(this@SessionService)
                if (!awaitingAnswer) break
                if (r !is DetectResult.Unavailable) {
                    awaitingAnswer = false
                    notifier.cancelAlert()
                    handleDetection(r, pendingAfterClaim)
                    break
                }
            }
        }
    }

    private fun answer(yes: Boolean) {
        if (!isSessionActive() || !awaitingAnswer) return
        awaitingAnswer = false
        notifier.cancelAlert()
        val afterClaim = pendingAfterClaim
        if (!afterClaim) videosChecked++
        if (yes) startTask(again = afterClaim) else goNextVideo(afterClaim)
    }

    private fun startTask(again: Boolean) {
        warnedLeftShopee = false
        val base = "Đang xem 10 phút để nhận xu. KHÔNG chuyển sang video khác cho đến khi hết giờ."
        notifier.alert(
            if (again) "Vẫn còn nhiệm vụ – bắt đầu chu kỳ 10 phút mới" else "Phát hiện nhiệm vụ xem 10 phút",
            base
        )
        enterPhase(Phase.TASK_RUNNING, Config.TASK_MS, base)

        // Theo dõi trạng thái nhiệm vụ (chỉ để thông tin, không tự đổi quy trình).
        helperJob = scope.launch {
            while (isActive) {
                delay(Config.TASK_MONITOR_INTERVAL_MS)
                if (paused || phase != Phase.TASK_RUNNING) continue
                val r = TaskDetector.detect(this@SessionService)
                if (phase != Phase.TASK_RUNNING) break
                message = when (r) {
                    is DetectResult.Found -> {
                        warnedLeftShopee = false
                        "$base Nhiệm vụ vẫn hiển thị trên màn hình."
                    }
                    is DetectResult.NotFound -> {
                        warnedLeftShopee = false
                        "$base (Hiện không thấy chữ nhiệm vụ – có thể Shopee đã đổi sang đồng hồ đếm. Cứ tiếp tục xem.)"
                    }
                    is DetectResult.Unavailable -> {
                        if (r.why == DetectResult.Why.NOT_ON_SCREEN && !warnedLeftShopee) {
                            warnedLeftShopee = true
                            notifier.alert(
                                "Bạn đã rời video Live?",
                                "Nhiệm vụ 10 phút đang chạy. Hãy quay lại video Live để Shopee tiếp tục tính thời gian."
                            )
                        }
                        "$base (Không đọc được màn hình: ${r.reason}.)"
                    }
                }
                publish()
            }
        }
    }

    private fun enterWaitingClaim() {
        val msg = "Đã đủ 10 phút. Hãy mở Shopee, kiểm tra và TỰ BẤM nhận xu. " +
            "Sau đó bấm \"ĐÃ NHẬN XU\" (ngay trên thông báo hoặc trong app)."
        notifier.alert("Hết 10 phút – kiểm tra và nhận xu", msg, withClaimAction = true)
        enterPhase(Phase.WAITING_CLAIM, 0L, msg)
    }

    private fun confirmClaimed() {
        if (phase != Phase.WAITING_CLAIM) return
        completedTasks++
        notifier.cancelAlert()
        enterPhase(
            Phase.TASK_DONE, 0L,
            "Đã hoàn thành nhiệm vụ thứ $completedTasks. Hãy để màn hình ở video Live hiện tại – app kiểm tra lại sau 5 giây."
        )
        helperJob = scope.launch {
            delay(Config.RECHECK_AFTER_CLAIM_DELAY_MS)
            while (paused) delay(1_000L)
            checkLiveVideo(afterClaim = true)
        }
    }

    // =====================================================================
    // Màn hình tắt / mở & wake lock
    // =====================================================================

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (Prefs.autoPauseOnScreenOff(context) && isSessionActive() && !paused) {
                        pause(byScreenOff = true)
                    }
                }
                Intent.ACTION_USER_PRESENT -> resumeAfterScreenOn()
                Intent.ACTION_SCREEN_ON -> {
                    val km = context.getSystemService(KeyguardManager::class.java)
                    if (km == null || !km.isKeyguardLocked) resumeAfterScreenOn()
                }
            }
        }
    }

    private fun resumeAfterScreenOn() {
        if (paused && pausedByScreenOff) resume()
    }

    private fun registerScreenReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TroLyXemXu:session").apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(12 * 60 * 60_000L) // tối đa 12 giờ để tránh giữ CPU mãi nếu có lỗi
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
    }
}
