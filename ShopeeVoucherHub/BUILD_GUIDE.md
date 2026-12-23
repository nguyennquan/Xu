# Build Shopee Voucher Hub

Project này độc lập với `TroLyXemXu/`: có Gradle Wrapper, workflow, script và khóa ký riêng.

| Thành phần | Phiên bản |
| --- | --- |
| JDK | 17 |
| Gradle | 8.14.3 (wrapper tự tải) |
| Android Gradle Plugin | 8.13.0 |
| compileSdk, targetSdk | 36 |
| minSdk | 26 |

`targetSdk 36` vì [Google Play yêu cầu](https://developer.android.com/google/play/requirements/target-sdk) app mới nhắm tới API 36 từ 31/08/2026.

## Build trên GitHub

Workflow: `.github/workflows/shopee-voucher-hub-build.yml`. Tự chạy khi push vào `main` hoặc mở Pull Request có thay đổi trong `ShopeeVoucherHub/`.

Chạy tay (sau khi workflow đã có trên `main`): tab **Actions**, **Shopee Voucher Hub Build**, **Run workflow**, chọn `debug` hoặc `debug-and-release`.

| Artifact | Nội dung | Giữ |
| --- | --- | --- |
| `ShopeeVoucherHub-Android-APK` | `ShopeeVoucherHub-debug.apk` và file `.sha256` | 30 ngày |
| `ShopeeVoucherHub-Android-Release-APK` | Bản Release đã ký, khi có đủ secrets | 30 ngày |
| `ShopeeVoucherHub-side-by-side` | Ảnh chụp test cài song song với Trợ lý Xem Xu | 14 ngày |
| `ShopeeVoucherHub-build-logs` | Log, chỉ có khi lỗi | 14 ngày |

Kiểm tra file tải về. Máy thực thi: máy Windows của bạn, PowerShell, quyền thường, đứng trong thư mục đã giải nén:

```powershell
(Get-FileHash .\ShopeeVoucherHub-debug.apk -Algorithm SHA256).Hash.ToLower()
```

Kết quả cần trùng với chuỗi trong `ShopeeVoucherHub-debug.apk.sha256`.

## Build trên máy

Mở **thư mục `ShopeeVoucherHub`** (không phải thư mục gốc repository) bằng Android Studio. Hoặc dùng dòng lệnh khi đã có JDK 17 và biến môi trường `ANDROID_HOME`.

Máy thực thi: máy của bạn, PowerShell, quyền thường, đứng trong `ShopeeVoucherHub`:

```powershell
.\gradlew.bat :app:assembleDebug
```

Kết quả cần thấy: `BUILD SUCCESSFUL`, file nằm ở `app\build\outputs\apk\debug\app-debug.apk`.

Chạy test và lint:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

Trên Linux hoặc macOS, thay `.\gradlew.bat` bằng `./gradlew`.

## Ký bản Release

Chỉ làm khi bạn muốn cập nhật app mà không phải gỡ bản cũ. **Dùng khóa riêng, không dùng khóa của Trợ lý Xem Xu.**

1. Tạo keystore. Máy thực thi: máy Windows của bạn, PowerShell, quyền thường, **ngoài thư mục repository**. `keytool` hỏi mật khẩu trực tiếp, đừng ghi mật khẩu vào lệnh:

   ```powershell
   keytool -genkeypair -v -keystore voucherhub.keystore -alias voucherhub -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Chép nội dung base64 vào clipboard:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\voucherhub.keystore")) | Set-Clipboard
   ```

3. Trên GitHub: **Settings**, **Secrets and variables**, **Actions**, **New repository secret**, tạo:

   | Secret | Giá trị |
   | --- | --- |
   | `VOUCHERHUB_KEYSTORE_BASE64` | Nội dung vừa chép |
   | `VOUCHERHUB_KEYSTORE_PASSWORD` | Mật khẩu keystore |
   | `VOUCHERHUB_KEY_ALIAS` | `voucherhub` |
   | `VOUCHERHUB_KEY_PASSWORD` | Mật khẩu khóa. Bỏ qua nếu giống mật khẩu keystore |

4. Chạy workflow với `debug-and-release`.

Sao lưu keystore và mật khẩu ở nơi an toàn. **Mất khóa là không cập nhật được app đã cài.** Không commit keystore lên GitHub. Chưa có secrets thì workflow vẫn build Debug APK và chỉ báo cảnh báo.

## Phát hành phiên bản mới

1. Tăng `versionCode` và `versionName` trong `app/build.gradle.kts`.
2. Ghi thay đổi vào `CHANGELOG.md`.
3. Mở Pull Request vào `main`, chờ workflow xanh.

## Xử lý lỗi build

| Lỗi | Cách xử lý |
| --- | --- |
| `SDK location not found` | Đặt `ANDROID_HOME`, hoặc mở project bằng Android Studio để nó tạo `local.properties` |
| `Unsupported class file major version` | Đang chạy JDK khác. Dùng JDK 17 |
| `429 Too Many Requests` từ Maven | Lỗi tạm thời của máy chủ thư viện. Chạy lại sau vài phút |
| Run đỏ ở bước test hoặc lint | Debug APK vẫn tải được. Mở `ShopeeVoucherHub-build-logs` để xem báo cáo |
| Run đỏ ở job "Cài song song" | Mở `ShopeeVoucherHub-side-by-side`, xem ảnh chụp và `emulator.log` |

Trước khi đưa lên Google Play, hãy cân nhắc đổi tên app: tên có chữ "Shopee" có thể bị từ chối vì chính sách nhãn hiệu và mạo danh.
