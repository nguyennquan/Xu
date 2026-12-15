# Trợ lý Xem Xu – ứng dụng Android hỗ trợ xem Shopee Drama / Shopee Video Live

Ứng dụng **đếm giờ, đọc chữ trên màn hình Shopee và nhắc bạn**. Mọi thao tác trong Shopee
(chuyển video, bấm nhận xu) **do bạn tự làm**. App không có quyền Internet, không bấm/vuốt thay bạn,
không giả lập lượt xem, không gọi API của Shopee.

- Ngôn ngữ: Kotlin · Android 8.0 (API 26) trở lên · targetSdk 35
- Build: Android Studio + Gradle 8.14.3 + Android Gradle Plugin 8.7.3 + Kotlin 2.0.21
- Package ứng dụng: `vn.trolyxem.app` · Package Shopee được theo dõi: `com.shopee.vn`

---

## 1. Phân tích tính khả thi (Bước 1)

| Yêu cầu | Khả thi? | Cách làm / giới hạn |
|---|---|---|
| Đếm ngược 60:00 Shopee Drama | ✅ Có | Foreground service + đồng hồ `elapsedRealtime` (không lệch khi máy bận). |
| Xác minh bạn *thật sự* đang xem Drama và Shopee có tính giờ | ❌ Không | Android không cho app khác biết Shopee tính giờ thế nào. App chỉ đếm giờ. |
| Tự mở khu vực Shopee Video Live | ⚠️ Một phần | App mở được **ứng dụng Shopee**. Đường dẫn thẳng tới tab Live chưa được kiểm chứng nên không dùng. Android 10+ cấm app chạy nền tự bật màn hình khác, nên khi hết 60 phút app **gửi thông báo**, bạn chạm vào để mở Shopee. |
| Sau mỗi 1 phút kiểm tra có nhiệm vụ "Xem 10 phút để nhận xu" | ⚠️ Có điều kiện | Dùng **Accessibility Service (Trợ năng) chỉ đọc** để đọc chữ trên màn hình Shopee. **Chưa kiểm chứng** việc giao diện Live của Shopee có cung cấp chữ cho Trợ năng hay không (nếu Shopee vẽ chữ dạng ảnh thì không đọc được). App có công cụ "Chụp chữ" để bạn kiểm tra, và có **chế độ hỏi thủ công** (Có/Không) khi không đọc được. |
| Tự vuốt sang video Live tiếp theo | 🚫 Không làm | App chỉ **nhắc** (chuông + thông báo). Tự vuốt trong Shopee là tự động hóa hành vi xem, đi ngược yêu cầu "không giả lập, không vượt cơ chế chống bot" và có rủi ro vi phạm điều khoản Shopee. Dịch vụ Trợ năng khai báo `canPerformGestures=false`. |
| Đếm ngược 10 phút, không chuyển video | ✅ Có | App nhắc "KHÔNG chuyển video"; nếu phát hiện bạn rời khỏi Shopee sẽ nhắc quay lại. |
| Theo dõi trạng thái nhiệm vụ trong 10 phút | ⚠️ Có điều kiện | Đọc lại màn hình mỗi 30 giây, chỉ để hiển thị thông tin. |
| Tự nhận xu | 🚫 Không làm (đúng yêu cầu) | Hết 10 phút app báo, **bạn tự bấm nhận xu** trong Shopee. |
| Biết bạn đã nhận xu xong | ⚠️ Không tự biết chắc | Thêm nút **ĐÃ NHẬN XU** (chỉ hiện khi cần, có ngay trên thông báo). Sau khi bấm, app chờ 5 giây rồi đọc lại màn hình: còn nhiệm vụ → chu kỳ 10 phút mới; hết → nhắc chuyển video. |
| Hoạt động khi tắt màn hình | ⚠️ Một phần | Đồng hồ của app vẫn chạy đúng (wake lock). Nhưng khi màn hình tắt, Trợ năng không đọc được màn hình, và **nhiều khả năng Shopee tạm dừng video nên không tính giờ** (chưa kiểm chứng). Vì vậy mặc định app **tự TẠM DỪNG khi tắt màn hình và tự TIẾP TỤC khi mở khóa**; có thể tắt tùy chọn này trong mục Thiết lập. |

**Giữ nguyên quy trình bạn yêu cầu:** 60 phút Drama → mỗi video Live 1 phút → nhiệm vụ 10 phút → nhận xu → kiểm tra lại. Các thời lượng nằm trong `Config` (file `Model.kt`).

**Phần bổ sung so với đề bài (và lý do):**
- Nút **ĐÃ NHẬN XU** và cặp nút **CÓ / KHÔNG có nhiệm vụ**: chỉ hiện khi cần, vì app không được tự nhận xu và có thể không đọc được màn hình.
- Mục **Thiết lập**: bật Trợ năng, quyền thông báo, tắt tối ưu pin, từ khóa nhận diện, công cụ chụp chữ – cần để app chạy ổn định và chỉnh được khi Shopee đổi chữ.

---

## 2. Kiến trúc (Bước 2)

```
MainActivity (giao diện tiếng Việt)
   │  gửi lệnh: BẮT ĐẦU / TẠM DỪNG / TIẾP TỤC / DỪNG / ĐÃ NHẬN XU / CÓ / KHÔNG
   ▼
SessionService (foreground service – máy trạng thái + đồng hồ + wake lock)
   │  StateFlow ──► MainActivity hiển thị đồng hồ, trạng thái, thống kê
   │  Notifier  ──► thông báo thường trực (đồng hồ đếm ngược) + thông báo nhắc có chuông
   ▼
TaskDetector (so khớp từ khóa, bỏ dấu tiếng Việt)
   ▼
ShopeeAccessibilityService (CHỈ ĐỌC chữ của cửa sổ com.shopee.vn khi được hỏi)
```

Máy trạng thái:

```
DRAMA 60' ─► LIVE_SCAN 1' ─kiểm tra─┬─ có nhiệm vụ ─► TASK_RUNNING 10' ─► WAITING_CLAIM
               ▲                    │                                        │ (bạn nhận xu,
               └── không có: nhắc ◄─┘                                        │  bấm ĐÃ NHẬN XU)
                   vuốt video                                                ▼
               ▲                                                        TASK_DONE
               └──── nhiệm vụ không còn ◄──── kiểm tra lại sau 5 giây ◄──────┘
                                              └── vẫn còn ─► TASK_RUNNING (chu kỳ mới)
Không đọc được màn hình ─► hỏi "Có/Không" + tự thử đọc lại mỗi 5 giây.
```

Lựa chọn công nghệ: Kotlin + giao diện XML View (đơn giản, ít thư viện), coroutines cho hẹn giờ,
foreground service loại `specialUse` (bắt buộc từ Android 14), Accessibility Service chỉ đọc.

---

## 3. Danh sách file (Bước 3)

```
TroLyXemXu/
├── settings.gradle.kts, build.gradle.kts, gradle.properties
├── gradlew, gradlew.bat, gradle/wrapper/ (Gradle Wrapper 8.14.3)
└── app/
    ├── build.gradle.kts, proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/vn/trolyxem/app/
        │   ├── MainActivity.kt               – giao diện, nút bấm, thiết lập
        │   ├── SessionService.kt             – máy trạng thái, đồng hồ, tắt/mở màn hình
        │   ├── ShopeeAccessibilityService.kt – đọc chữ màn hình Shopee (chỉ đọc)
        │   ├── TaskDetector.kt               – nhận diện nhiệm vụ theo từ khóa
        │   ├── Notifier.kt                   – kênh và nội dung thông báo
        │   ├── Prefs.kt                      – lưu từ khóa, tùy chọn tự tạm dừng
        │   └── Model.kt                      – Config, Phase, SessionState, định dạng giờ
        └── res/ (layout, values, xml/accessibility_service_config.xml, drawable, mipmap)
```

---

## 4. Tạo project và biên dịch APK (Bước 4)

**Máy thực hiện:** máy tính Windows (hoặc macOS/Linux) có Internet. Không cần quyền Administrator nếu cài Android Studio cho riêng user.

1. Tải và cài **Android Studio** bản ổn định mới nhất từ trang chính thức: https://developer.android.com/studio
   (lần đầu mở, chọn *Standard* để nó tự cài Android SDK).
2. Giải nén `TroLyXemXu.zip` vào thư mục **không có dấu tiếng Việt/khoảng trắng**, ví dụ `C:\Android\TroLyXemXu`.
3. Android Studio → **File › Open** → chọn thư mục `TroLyXemXu` (thư mục chứa `settings.gradle.kts`) → **Trust Project**.
4. Chờ **Gradle Sync** chạy xong (thanh tiến trình dưới cùng). Lần đầu sẽ tải Gradle và thư viện (vài trăm MB).
   - Nếu báo thiếu **Android SDK Platform 35** → bấm dòng link *Install missing platform…* trong thông báo lỗi.
   - Nếu Android Studio đề nghị **nâng cấp Android Gradle Plugin** → có thể bỏ qua; cấu hình hiện tại đã được chọn tương thích nhau.
5. Biên dịch APK:
   - Menu **Build › Build App Bundle(s) / APK(s) › Build APK(s)**
     (bản Android Studio mới hơn: **Build › Generate App Bundles or APKs › Generate APKs**).
   - Hoặc trong tab **Terminal** của Android Studio (PowerShell trên Windows), tại thư mục project:
     ```powershell
     .\gradlew.bat assembleDebug
     ```
     Kết quả cần thấy: `BUILD SUCCESSFUL`.
6. File APK nằm tại: `app\build\outputs\apk\debug\app-debug.apk`
   (bản debug được ký bằng khóa debug – đủ để cài dùng cá nhân).

---

## 5. Kiểm tra lỗi và độ ổn định (Bước 5)

**Đã kiểm tra khi viết mã (có output thực tế):**
- Cú pháp toàn bộ file Kotlin bằng Kotlin compiler 2.0.21: 0 lỗi cú pháp.
- Unit test phần nhận diện từ khóa và định dạng đồng hồ: 10/10 đạt (có dấu, không dấu, chữ bị tách nhiều ô, không khớp, 60:00, 01:05:09…).
- Toàn bộ file XML hợp lệ; mọi tham chiếu `@string/@color/@drawable/R.id` đều tồn tại.

**Chưa kiểm tra được (cần bạn chạy):** biên dịch đầy đủ với Android SDK (môi trường soạn mã không tải được Android SDK), chạy trên điện thoại thật, và việc Shopee có cung cấp chữ cho Trợ năng hay không.

**Lỗi build thường gặp:**

| Thông báo lỗi | Cách xử lý |
|---|---|
| `SDK location not found` | Mở project bằng Android Studio (nó tự tạo `local.properties`). |
| `Failed to find target with hash string 'android-35'` | **Tools › SDK Manager** → tick *Android 15.0 (API 35)* → Apply. |
| Lỗi liên quan JDK / `Unsupported class file major version` | **Settings › Build, Execution, Deployment › Build Tools › Gradle › Gradle JDK** = *jbr-21 (Embedded JDK)*. |
| Không tải được thư viện (mạng công ty/proxy) | **Settings › Appearance & Behavior › System Settings › HTTP Proxy**, hoặc build ở mạng khác. |
| Lỗi khác | Mở tab **Build**, copy các dòng bắt đầu bằng `e:` hoặc `error:` (không cần copy cả log) và gửi lại. |

**Kiểm thử trên điện thoại (nên làm theo thứ tự):**
1. Mở app → **Cho phép thông báo** → **Tắt tối ưu pin cho app**.
2. **Mở cài đặt Trợ năng** → bật *Trợ lý Xem Xu – đọc màn hình Shopee* (xem mục 6 nếu công tắc bị mờ). Quay lại app phải thấy dòng xanh "ĐANG BẬT".
3. **Hiệu chỉnh từ khóa:** mở Shopee tới một video Live **đang có** nhiệm vụ xem 10 phút → quay lại app bấm **Chụp chữ Shopee sau 5 giây** → app mở Shopee, đợi thông báo "Đã chụp chữ" → về app bấm **Xem chữ đã chụp**.
   - Nếu thấy dòng chữ nhiệm vụ trong danh sách → chép đúng cụm đó vào ô từ khóa → **Lưu từ khóa**.
   - Nếu danh sách gần như trống hoặc không có chữ nhiệm vụ → Shopee không cung cấp chữ cho Trợ năng ở màn hình đó; app vẫn chạy ở **chế độ hỏi thủ công**.
4. Chạy thử đầy đủ: BẮT ĐẦU → kiểm tra TẠM DỪNG/TIẾP TỤC → khóa màn hình rồi mở lại (phải tự tạm dừng/tự tiếp tục) → DỪNG.
5. *(Tùy chọn, chỉ để thử nhanh)* có thể tạm sửa `DRAMA_MS` trong `Model.kt` thành `2 * 60_000L` để không phải chờ 60 phút, build lại để thử, **sau đó nhớ trả về `60 * 60_000L`** rồi build bản dùng thật.

---

## 6. Cài APK lên điện thoại (Bước 6)

**Cách 1 – chép file (đơn giản nhất):**
1. Chép `app-debug.apk` sang điện thoại (cáp USB, Google Drive, Zalo "Truyền file"…).
2. Mở file bằng ứng dụng **Tệp/Files** → khi được hỏi, bật **Cho phép từ nguồn này** (cài ứng dụng không rõ nguồn gốc) cho ứng dụng Tệp → **Cài đặt**.
3. Nếu Google Play Protect cảnh báo ứng dụng chưa được xác minh: đây là app bạn tự build, chọn *Chi tiết* → **Vẫn cài đặt**.

**Cách 2 – ADB (nếu đã quen):** bật *Tùy chọn nhà phát triển › Gỡ lỗi USB*, cắm cáp, trên máy tính (PowerShell, thư mục `platform-tools` của Android SDK):
```powershell
.\adb.exe devices                       # phải thấy thiết bị ở trạng thái "device"
.\adb.exe install -r C:\Android\TroLyXemXu\app\build\outputs\apk\debug\app-debug.apk
```
Kết quả cần thấy: `Success`.

**Sau khi cài – bắt buộc trên Android 13 trở lên:** app cài từ APK bị Android chặn bật Trợ năng ("Cài đặt bị hạn chế").
Mở **Cài đặt › Ứng dụng › Trợ lý Xem Xu › menu ⋮ (góc trên phải) › Cho phép cài đặt bị hạn chế**, xác thực, rồi quay lại bật Trợ năng.
(Tên mục có thể khác nhẹ tùy hãng.)

**Máy Xiaomi / OPPO / vivo / Samsung:** ngoài "tắt tối ưu pin", nên bật *Tự khởi chạy (Autostart)* và đặt pin của app là *Không hạn chế*, nếu không hệ thống có thể đóng app giữa phiên.

---

## 7. Cách dùng hằng ngày

1. Mở app → **BẮT ĐẦU** → app tự mở Shopee → bạn vào **Shopee Drama** và xem.
2. Hết **60:00**: chuông báo → chạm thông báo để mở Shopee → vào **Shopee Video Live**.
3. Mỗi **1 phút** app đọc màn hình:
   - Không có nhiệm vụ → chuông "Chuyển sang video Live tiếp theo" → **bạn tự vuốt**.
   - Có nhiệm vụ → đếm **10:00**, đừng chuyển video.
   - Không đọc được → thông báo hỏi **Có nhiệm vụ / Không có** (trả lời ngay trên thông báo).
4. Hết 10 phút → **bạn tự bấm nhận xu trong Shopee** → kéo thanh thông báo bấm **Đã nhận xu** (nên bấm trên thông báo để màn hình Shopee vẫn hiển thị, app kiểm tra lại được ngay).
5. Lặp lại tới khi bạn bấm **DỪNG**. Màn hình chính hiển thị: trạng thái, đồng hồ, tổng thời gian hoạt động, số nhiệm vụ đã hoàn thành, số video Live đã kiểm tra.

---

## 8. Quyền và an toàn dữ liệu

| Quyền | Dùng để |
|---|---|
| `POST_NOTIFICATIONS` | Nhắc khi chuyển giai đoạn |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Giữ đồng hồ chạy khi bạn ở trong Shopee |
| `WAKE_LOCK` | Đồng hồ báo đúng giờ (nhả ra khi tạm dừng/dừng) |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Hiện hộp thoại tắt tối ưu pin (bạn tự chọn) |
| Trợ năng (bạn bật thủ công) | Chỉ đọc chữ của cửa sổ `com.shopee.vn` |

- **Không có quyền INTERNET** → app không thể gửi dữ liệu ra ngoài.
- Chữ đọc được chỉ giữ trong bộ nhớ (lần chụp gần nhất), mất khi app đóng; không ghi file.
- Bạn vẫn là người chịu trách nhiệm tuân thủ thể lệ chương trình xu của Shopee.

---

## 9. Tùy chỉnh khi cần

- **Shopee đổi chữ nhiệm vụ:** sửa trong ô *Từ khóa nhận diện* trong app (không cần build lại).
- **App Shopee của bạn có package khác `com.shopee.vn`:** sửa ở 3 chỗ rồi build lại:
  `Config.SHOPEE_PACKAGE` (Model.kt), `android:packageNames` (res/xml/accessibility_service_config.xml), thẻ `<queries>` (AndroidManifest.xml).
- **Thời lượng:** `Config` trong `Model.kt` (giữ đúng 60 phút / 1 phút / 10 phút theo quy trình).
