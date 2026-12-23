# Shopee Voucher Hub

Ứng dụng Android giúp lưu, phân loại, so sánh và nhắc giờ voucher Shopee Việt Nam.

> **Ứng dụng độc lập.** Không liên kết với Shopee và không được Shopee bảo trợ. App không đăng nhập Shopee, không đọc dữ liệu tài khoản và không tự nhận voucher thay bạn.

## App chưa làm được gì

**App chưa tự động thu thập voucher.** Chưa có nguồn chính thức nào dùng được mà không cần Shopee hoặc đối tác cấp quyền. Vì vậy bạn tự đưa voucher vào app bằng cách dán, chia sẻ, chọn file hoặc nhập tay. Chi tiết: [DATA_SOURCES.md](DATA_SOURCES.md).

## Cài lên điện thoại

Cần Android 8.0 trở lên.

1. Trên GitHub, mở tab **Actions**, chọn **Shopee Voucher Hub Build**, mở lần chạy mới nhất có dấu xanh.
2. Kéo xuống mục **Artifacts**, tải `ShopeeVoucherHub-Android-APK` (cần đăng nhập GitHub).
3. Giải nén, chép `ShopeeVoucherHub-debug.apk` vào điện thoại rồi mở file.
4. Android hỏi quyền cài ứng dụng không rõ nguồn gốc: chỉ cho phép với ứng dụng quản lý file bạn đang dùng.

App cài song song được với Trợ lý Xem Xu vì hai app có package name và vùng dữ liệu riêng.

## Thêm voucher

| Cách | Làm thế nào |
| --- | --- |
| Chia sẻ từ app khác | Chọn văn bản có voucher, bấm **Chia sẻ**, chọn **Thêm voucher** |
| Dán | Trang chủ, **Thêm voucher**, **Dán** |
| File | **Thêm voucher**, **Chọn file**, nhận JSON hoặc CSV. Mẫu nằm trong [`samples/`](samples) |
| Nhập tay | **Thêm voucher**, **Nhập tay** |

Ví dụ văn bản app đọc được:

```text
Giảm 15% tối đa 100K cho đơn từ 500K. Nhập mã SALE1212. HSD: 23:59 12/12/2026
```

App luôn cho bạn xem lại trước khi lưu. Chỗ nào không đọc được thì app cảnh báo và để trống, không tự đoán.

## Các màn hình

- **Trang chủ**: đợt sale gần nhất và đếm ngược, voucher sắp hết hạn, sắp phát hành, giảm nhiều, Freeship, mới cập nhật.
- **Voucher**: tìm kiếm không cần gõ dấu, lọc và sắp xếp.
- **Săn sale**: lịch 1/1 đến 12/12, giữa tháng, cuối tháng, Black Friday. Đây là **lịch dự kiến** theo quy luật ngày, chưa phải lịch Shopee công bố. Flash Sale và chiến dịch riêng bạn tự thêm bằng dấu **+**.
- **Ví voucher**: voucher bạn đã lưu, đánh dấu đã lưu trên Shopee, đã dùng, ghi chú.
- **Cá nhân**: nguồn dữ liệu, giao diện sáng tối, thông báo, xuất file.
- **Tính giảm giá**: nhập giá trị đơn hàng, app xếp voucher tiết kiệm nhiều nhất lên đầu và nói rõ voucher nào thiếu điều kiện gì.

Mức tiết kiệm là **ước tính cho từng voucher riêng lẻ**. App không cộng dồn voucher và không đảm bảo voucher áp dụng được khi thanh toán.

## Cập nhật app

Bản mới chỉ cài đè được nếu **cùng khóa ký** với bản cũ. Debug APK build trên GitHub dùng khóa tạm, mỗi lần build một khóa khác, nên thường phải gỡ bản cũ trước. **Gỡ app sẽ mất dữ liệu**, vì vậy hãy làm theo thứ tự:

1. **Cá nhân**, **Xuất voucher ra file**.
2. Gỡ bản cũ, cài bản mới.
3. **Thêm voucher**, **Chọn file**, chọn file vừa xuất.

File xuất chứa thông tin voucher, không chứa ghi chú và đánh dấu trong ví. Muốn cập nhật không mất dữ liệu thì dùng bản Release có khóa ký cố định, xem [BUILD_GUIDE.md](BUILD_GUIDE.md#ký-bản-release).

## Xử lý lỗi thường gặp

| Hiện tượng | Nguyên nhân và cách xử lý |
| --- | --- |
| "Ứng dụng chưa được cài đặt" | Bản cũ khác khóa ký. Xuất dữ liệu, gỡ bản cũ rồi cài lại |
| Không có thông báo | **Cá nhân**, **Thông báo**, bấm **Cho phép thông báo**. Kiểm tra thêm chế độ tiết kiệm pin của máy |
| Thông báo đến trễ | WorkManager có thể trễ vài phút khi máy tiết kiệm pin. App không dùng báo thức chính xác |
| "File không dùng bảng mã UTF-8" | Trong Excel, chọn **Save As**, định dạng **CSV UTF-8** |
| Bấm cập nhật báo chưa có nguồn tự động | Đúng thiết kế: chưa có nguồn mạng nào được cấu hình |
| Bấm **Mở Shopee** lại ra trình duyệt | Máy chưa cài Shopee hoặc Shopee không nhận link đó |

## Tài liệu khác

- [ARCHITECTURE.md](ARCHITECTURE.md): cấu trúc code và database
- [DATA_SOURCES.md](DATA_SOURCES.md): nguồn dữ liệu, định dạng file, cách nối API sau này
- [BUILD_GUIDE.md](BUILD_GUIDE.md): build trên máy và trên GitHub
- [CHANGELOG.md](CHANGELOG.md): lịch sử phiên bản
