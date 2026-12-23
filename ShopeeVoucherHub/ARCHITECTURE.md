# Kiến trúc

Một module Android `:app`, Kotlin, Jetpack Compose, MVVM. Dữ liệu trên máy là gốc, nên app dùng được khi không có mạng.

```text
UI (Compose)  ->  ViewModel  ->  Repository  ->  Room
                                     |
                                     +-------->  DataSource (OkHttp, file, văn bản)
Notification (WorkManager)  ->  Repository + NoticePlanner
```

| Thư mục | Trách nhiệm |
| --- | --- |
| `domain/` | Business logic thuần Kotlin: tính giảm giá, xếp hạng, lọc, loại trùng, lịch sale, đọc văn bản và file, quyết định nhắc gì. Không phụ thuộc Android |
| `data/local/` | Room: bảng, DAO, database |
| `data/prefs/` | DataStore: giao diện và tùy chọn thông báo |
| `data/source/` | Năm adapter nguồn dữ liệu |
| `data/repo/` | Gộp, cập nhật, đồng bộ, ví cá nhân |
| `notify/` | Kênh thông báo và worker |
| `share/` | Mở Shopee, sao chép, chia sẻ, nhận nội dung chia sẻ |
| `ui/` | Mỗi màn hình một thư mục, gồm ViewModel và composable |
| `AppContainer.kt` | Tạo và nối các thành phần |

## Database `shopee_voucher_hub.db`

| Bảng | Nội dung |
| --- | --- |
| `vouchers` | Voucher |
| `voucher_categories` | 10 danh mục |
| `sale_events` | Lịch sale dự kiến và sự kiện tự thêm |
| `favorite_vouchers` | Ví: đã lưu trên Shopee, đã dùng, ghi chú |
| `voucher_history` | Lịch sử thêm, sửa, xóa |
| `data_source_logs` | Nhật ký cập nhật nguồn, giữ 90 ngày |
| `user_settings` | Bật tắt và địa chỉ nguồn |
| `sent_notices` | Lời nhắc đã gửi, để không nhắc lặp |

Đổi cấu trúc bảng: tăng `version`, viết `Migration`, commit file schema mới trong `app/schemas/`. Không dùng `fallbackToDestructiveMigration` vì sẽ xóa dữ liệu của người dùng.

## Quyết định chính

- **Trạng thái không lưu trong database** mà tính theo giờ hiện tại, nên không bao giờ lệch. Trạng thái (`VoucherStatus`) tách khỏi mức xác minh (`Verification`).
- **Thiếu dữ liệu thì để `null`.** Giao diện hiện "Nguồn không cung cấp", bộ tính giảm giá trả về "Thiếu dữ liệu để tính".
- **Giờ Việt Nam cố định** (`Asia/Ho_Chi_Minh`), không theo múi giờ của máy.
- **Xu không quy đổi ra tiền**, nên xếp riêng sau voucher giảm tiền.
- **Upsert, không `REPLACE`**: `REPLACE` xóa dòng cũ và kéo theo mất ví.
- **Tiết kiệm pin**: chỉ hẹn một công việc ở mốc nhắc gần nhất. Đồng bộ nền chỉ tồn tại khi có nguồn mạng đã cấu hình.
- **Chưa dùng Retrofit**: chỉ có một lệnh GET nên OkHttp là đủ. Thêm Retrofit khi có API thật.

## Bảo mật

- App chỉ khai báo quyền `INTERNET` và `POST_NOTIFICATIONS`. Thư viện WorkManager tự thêm `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`. Không quyền nào đọc được dữ liệu của app khác.
- Chỉ mở link `https` thuộc Shopee Việt Nam. Chỉ nhận file qua `content://`.
- Tắt HTTP không mã hóa và tắt sao lưu lên cloud.
- Không lưu mật khẩu, cookie hay token. APK không chứa API key.
