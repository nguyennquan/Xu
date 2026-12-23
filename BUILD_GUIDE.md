# Hướng dẫn build APK trên GitHub Actions

GitHub build file APK của ứng dụng Trợ lý Xem Xu trên máy chủ của GitHub. Bạn chỉ cần trình duyệt và tài khoản GitHub, không cần cài Android Studio.

| Mục | Giá trị |
| --- | --- |
| Project Android | Thư mục `TroLyXemXu/`, module `app` |
| Package name | `vn.trolyxem.app` |
| Workflow | [Android Build](https://github.com/nguyennquan/Xu/actions/workflows/android-build.yml), file [`.github/workflows/android-build.yml`](.github/workflows/android-build.yml) |
| Máy build trên cloud | Ubuntu 26.04, JDK 17, Android SDK Platform 35, Build Tools 34.0.0 |
| Phiên bản của project | Gradle Wrapper 8.14.3, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 |

## 1. Khi nào workflow chạy

| Sự kiện | APK được build |
| --- | --- |
| Có commit mới trên `main`: merge Pull Request, `git push`, hoặc sửa và upload file trên trang web GitHub | Debug |
| Mở Pull Request vào `main`, hoặc thêm commit vào Pull Request đó | Debug |
| Bấm **Run workflow** (mục 2) | Debug, hoặc cả Debug và Release |

Mỗi lần chạy, workflow làm lần lượt:

1. Kiểm tra cấu trúc project, cài JDK và Android SDK theo cấu hình của project.
2. Kiểm tra Gradle Wrapper và dependencies.
3. Build Debug APK, kiểm tra package name, version, dung lượng, chữ ký và tạo SHA-256 checksum.
4. Upload APK.
5. Chạy unit test và lint.

Một lần chạy mất khoảng 2 đến 3 phút. Kết quả kiểm tra APK nằm ở trang Summary của lần chạy. Dấu tích xanh nghĩa là mọi bước đều đạt. Dấu X đỏ nghĩa là có bước lỗi, xem mục 4.

## 2. Build APK thủ công

1. Mở [trang workflow Android Build](https://github.com/nguyennquan/Xu/actions/workflows/android-build.yml), hoặc vào repository, chọn tab **Actions** rồi chọn **Android Build** ở cột bên trái.
2. Bấm **Run workflow** ở phía trên danh sách các lần chạy.
3. Giữ branch `main` và chọn loại APK:
   - `debug`: chỉ build Debug APK.
   - `debug-and-release`: build thêm Release APK. Cần cấu hình khóa ký trước (mục 6). Nếu chưa cấu hình, workflow vẫn build Debug APK, bỏ qua Release APK và hiện cảnh báo.
4. Bấm nút **Run workflow** màu xanh. Lần chạy mới xuất hiện trong danh sách sau vài giây.

Nút **Run workflow** chỉ xuất hiện khi file workflow đã có trên branch `main`.

## 3. Tải và cài APK

1. Đăng nhập GitHub. Repository là Public nhưng GitHub vẫn yêu cầu đăng nhập mới cho tải artifact.
2. Vào **Actions**, chọn lần chạy có dấu tích xanh.
3. Kéo xuống phần **Artifacts** và bấm `Xu-Android-APK` để tải file ZIP.
4. Giải nén. Bên trong có `Xu-debug.apk` và file checksum `Xu-debug.apk.sha256`.
5. Chép `Xu-debug.apk` sang điện thoại và cài theo mục 6 của [TroLyXemXu/README.md](TroLyXemXu/README.md), gồm cả bước **Cho phép cài đặt bị hạn chế** trên Android 13 trở lên.

Artifact được giữ 30 ngày rồi GitHub tự xóa. Khi đã hết hạn thì build lại theo mục 2. Vì repository là Public, người khác có tài khoản GitHub cũng xem được log và tải được APK.

Muốn chắc chắn file tải về không bị hỏng, mở PowerShell trên máy Windows trong thư mục vừa giải nén (không cần quyền Administrator) và so sánh hai giá trị:

```powershell
(Get-FileHash .\Xu-debug.apk -Algorithm SHA256).Hash
```

```powershell
Get-Content .\Xu-debug.apk.sha256
```

Hai chuỗi 64 ký tự phải giống nhau, không phân biệt chữ hoa và chữ thường.

### Nên dùng Debug APK hay Release APK

| | Debug APK | Release APK |
| --- | --- | --- |
| Khóa ký | Khóa debug, mỗi lần build trên cloud tạo một khóa mới | Khóa riêng của bạn, không đổi |
| Cài đè bản mới lên bản cũ | Không được, phải gỡ app cũ trước | Được, giữ nguyên thiết lập |
| Phù hợp với | Thử nhanh | Dùng hằng ngày và cập nhật lâu dài |

Gỡ app sẽ mất từ khóa và tùy chọn đã lưu, đồng thời phải bật lại Trợ năng. Chuyển từ Debug APK sang Release APK cũng phải gỡ app một lần vì hai bản có khóa ký khác nhau.

## 4. Xem build log

1. Vào **Actions**, chọn lần chạy cần xem, rồi bấm job **Build APK**.
2. Bấm vào bước có dấu X đỏ để mở log của bước đó.
3. Gõ vào ô **Search logs** một trong các từ sau để nhảy tới dòng lỗi: `e: ` (lỗi code Kotlin), `error:`, `What went wrong` (lỗi Gradle).

Khi lần chạy bị lỗi, phần **Artifacts** có thêm `Xu-build-logs`, gồm log đầy đủ của Gradle và báo cáo unit test, lint. Artifact này được giữ 14 ngày.

## 5. Xử lý lỗi build

Tìm dòng trong log giống với cột đầu tiên:

| Dòng trong log | Nguyên nhân | Cách xử lý |
| --- | --- | --- |
| `status code 429 from server: Too Many Requests` hoặc lỗi kết nối khi tải thư viện | Kho thư viện tạm thời từ chối hoặc mạng chập chờn, không phải lỗi của project | Đợi vài phút, mở lần chạy đó, bấm **Re-run jobs** rồi **Re-run failed jobs** |
| `e: file:///.../Model.kt:65:47 ...` | Lỗi code Kotlin, hai số cuối là dòng và cột | Sửa đúng vị trí đó rồi commit lại |
| `Không tải được các dependency có chữ FAILED ngay phía trên` | Sai tên hoặc version của thư viện trong `app/build.gradle.kts` | Sửa khai báo thư viện. Nếu không vừa sửa gì thì chạy lại như dòng đầu tiên |
| `requires libraries and applications that depend on it to compile against version 36 or later` | Thư viện cần SDK mới hơn `compileSdk = 35` của project | Dùng version cũ hơn của thư viện đó. Muốn nâng `compileSdk` thì phải nâng cả Android Gradle Plugin, vì bản 8.7 chỉ hỗ trợ tới API 35 |
| `Thiếu file TroLyXemXu/...` | File của project bị xóa, đổi tên hoặc chuyển thư mục | Khôi phục file đó |
| `Package name là '...', mong đợi '...'` | `applicationId` đã bị đổi | Trả lại `vn.trolyxem.app`. Nếu đổi có chủ ý, sửa `PACKAGE_NAME` trong workflow cho khớp |
| Bước **Chạy unit test và lint** màu đỏ | Có test không đạt hoặc lint tìm thấy lỗi | Xem báo cáo trong `Xu-build-logs`. Debug APK của lần chạy đó vẫn tải được |
| `keystore password was incorrect` | Sai `ANDROID_KEYSTORE_PASSWORD` | Nhập lại secret (mục 6) |
| `does not contain a key` | Sai `ANDROID_KEY_ALIAS` | Nhập lại secret đúng với alias của keystore (mục 6) |
| `ANDROID_KEYSTORE_BASE64 không phải chuỗi base64 hợp lệ` | Dán thiếu hoặc dán nhầm nội dung | Làm lại bước 2 của mục 6 |

Cảnh báo `gradlew chưa có quyền thực thi trong Git` không làm hỏng build, workflow đã tự xử lý.

## 6. Cấu hình khóa ký Release (keystore)

Android chỉ cho cài đè khi bản mới được ký cùng khóa với bản đang cài, nên mọi Release APK phải dùng chung một keystore. Nếu mất file keystore hoặc mật khẩu, bạn không thể phát hành bản cập nhật cài đè lên app đã cài.

**Nếu bạn đã từng ký ứng dụng này bằng một keystore, hãy dùng lại đúng file đó và bỏ qua bước 1.**

### Bước 1. Tạo keystore, chỉ làm một lần

Thực hiện trên máy tính Windows của bạn, trong PowerShell. Lệnh `keytool` có sẵn trong JDK. Nếu máy chưa có JDK, cài bằng lệnh sau (Windows có thể hỏi quyền Administrator), rồi mở một cửa sổ PowerShell mới:

```powershell
winget install Microsoft.OpenJDK.21
```

Tạo keystore, không cần quyền Administrator:

```powershell
keytool -genkeypair -v -keystore "$HOME\xu-release.jks" -alias xu-release -keyalg RSA -keysize 4096 -validity 10000
```

- Mật khẩu cần ít nhất 6 ký tự và không hiện ra khi gõ.
- Các câu hỏi về tên và tổ chức có thể bấm Enter để bỏ qua. Thông tin này nằm công khai trong APK.
- Câu hỏi cuối cùng (`Is CN=... correct?`) phải gõ `yes`.
- Kết quả cần thấy là dòng `[Storing ...xu-release.jks]`.

Sao lưu file `xu-release.jks` và mật khẩu ở ít nhất hai nơi an toàn. GitHub không cho xem lại secret đã lưu nên không thể lấy lại keystore từ đó.

### Bước 2. Lưu keystore vào GitHub Secrets

Lệnh sau đổi file keystore thành chuỗi base64 và chép vào clipboard. Chạy trong PowerShell trên máy có file keystore, không cần quyền Administrator. Lệnh chạy đúng sẽ không in gì ra màn hình:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\xu-release.jks")) | Set-Clipboard
```

Trên GitHub, mở repository, vào **Settings**, **Secrets and variables**, **Actions**, rồi bấm **New repository secret** để tạo từng secret:

| Name | Secret |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Dán chuỗi vừa chép (Ctrl+V) |
| `ANDROID_KEYSTORE_PASSWORD` | Mật khẩu của keystore |
| `ANDROID_KEY_ALIAS` | `xu-release`, hoặc alias của keystore bạn đang có |
| `ANDROID_KEY_PASSWORD` | Chỉ tạo khi keystore cũ dùng mật khẩu riêng cho key |

### Bước 3. Build Release APK

Làm theo mục 2 và chọn `debug-and-release`. Khi chạy xong, phần **Artifacts** có thêm `Xu-Android-Release-APK`, bên trong là `Xu-release.apk` và file checksum.

Trang Summary ghi **SHA-256 của chứng thư ký**. Giá trị này phải giống nhau ở mọi bản Release. Nếu khác, bản đó đã được ký bằng một keystore khác và sẽ không cài đè được.

### Giữ an toàn cho khóa ký

- Không đưa file keystore lên repository. `.gitignore` đã chặn `*.jks`, `*.keystore`, `*.p12`, `*.pfx` khi dùng lệnh `git`, nhưng không chặn khi bạn tự upload file trên trang web GitHub.
- Không dán mật khẩu hoặc chuỗi base64 vào issue, Pull Request, chat hay file cấu hình.
- Workflow chỉ đọc giá trị của secret trong bước **Ký Release APK** và xóa file keystore tạm ngay sau khi ký. GitHub tự che giá trị secret trong log.

## 7. Cập nhật phiên bản APK

1. Mở [TroLyXemXu/app/build.gradle.kts](TroLyXemXu/app/build.gradle.kts) trên GitHub và bấm biểu tượng bút chì (**Edit this file**).
2. Trong khối `defaultConfig`, sửa hai dòng sau:

   ```kotlin
   versionCode = 2        // số nguyên, tăng thêm 1 ở mỗi bản phát hành
   versionName = "1.1"    // tên phiên bản hiển thị cho người dùng
   ```

3. Bấm **Commit changes**. Commit vào `main` thì workflow tự build Debug APK. Cần Release APK thì chạy thủ công với `debug-and-release` (mục 2).
4. Kiểm tra `versionName` và `versionCode` ở trang Summary của lần chạy.

Android không cho cài đè bản có `versionCode` thấp hơn bản đang cài.

## 8. Khi nâng cấp công cụ build

- `compileSdk`: workflow tự đọc từ `app/build.gradle.kts` và cài SDK Platform tương ứng.
- Android Gradle Plugin: xem release notes của bản mới để biết JDK và Build Tools cần dùng, rồi sửa `java-version` và `BUILD_TOOLS_VERSION` trong workflow.
- GitHub Actions: các action được ghim theo commit SHA. Muốn nâng version, lấy SHA của tag mới trên trang Releases của action đó và sửa cả SHA lẫn chú thích version ở cuối dòng.
