# Nguồn dữ liệu

Khảo sát ngày 23/12/2026. Mỗi kết luận ghi rõ đã xác minh đến đâu.

## Kết luận

**Chưa có nguồn tự động nào được tích hợp.** Mọi nguồn chính thức tìm thấy đều cần tài khoản được duyệt và khóa bí mật, thứ không được đặt trong APK. App hoạt động đầy đủ với dữ liệu do bạn đưa vào.

| Nguồn | Tình trạng | Xác minh được gì |
| --- | --- | --- |
| Shopee Open Platform | Chưa dùng được | API dành cho người bán, ký HMAC-SHA256 bằng partner key. Thông tin này lấy từ [thư viện của bên thứ ba](https://pkg.go.dev/github.com/ultramcu/go-shopee), **chưa đọc được tài liệu gốc** tại open.shopee.com. Giả thuyết: chỉ trả về voucher của shop đã ủy quyền, không phải voucher toàn sàn |
| Shopee Affiliate Open API | Chưa dùng được | GraphQL, cần AppId và Secret sau khi được duyệt, theo [mã nguồn của bên thứ ba](https://github.com/gregojoao/shopee-affiliate). **Chưa biết** API có trả về mã voucher hay không |
| ACCESSTRADE Việt Nam | Khả thi nhất để thử tiếp | Tài liệu chính thức có [API thông tin khuyến mãi](https://developers.accesstrade.vn/api-accesstrade-tai-lieu-tich-hop/get-promotional-information) với bộ lọc `merchant` và `coupon`, cần header `Authorization: Token`. **Chưa biết** hiện có dữ liệu Shopee không, và điều khoản có cho hiển thị lại trong app riêng không |
| Đọc trực tiếp trang shopee.vn | **Không làm** | Chưa đọc được nguyên văn điều khoản Shopee Việt Nam. [Một bài của bên thứ ba](https://scrapeops.io/websites/shopee/) dẫn điều khoản Shopee Malaysia cấm sao chép tự động khi chưa được đồng ý bằng văn bản. Shopee Philippines [cấm bot và emulator](https://help.shopee.ph/4/article/81206-%5BAccount-Security%5D-Can-I-use-an-emulator%2C-APK-file%2C-or-any-similar-software-to-access-Shopee-(ENG)) |

App **không** dùng: API nội bộ, cookie hay session đăng nhập, reverse engineering, vượt CAPTCHA, bot nhận voucher, Accessibility Service.

## Năm adapter

Bật tắt riêng trong **Cá nhân**, **Nguồn dữ liệu**. Code: `data/source/VoucherSources.kt`.

| Adapter | Mặc định | Dữ liệu vào | Nhãn xác minh |
| --- | --- | --- | --- |
| `OfficialShopeeSource` | Tắt, chưa cấu hình | Backend riêng của bạn, có quyền từ Shopee | Nguồn đã xác nhận |
| `AuthorizedPartnerSource` | Tắt, chưa cấu hình | Backend riêng của bạn, có quyền từ đối tác | Nguồn đã xác nhận |
| `PublicPromotionSource` | Tắt, chưa cấu hình | File JSON công khai qua HTTPS mà bạn được phép dùng | Chưa xác minh |
| `ManualVoucherSource` | Bật | Nhập tay, dán, chia sẻ | Chưa xác minh, hoặc bạn tự xác nhận |
| `FileImportSource` | Bật | File JSON hoặc CSV | Chưa xác minh |

Chỉ nhập địa chỉ backend mà bạn kiểm soát vào hai nguồn đầu, vì app sẽ gắn nhãn "Nguồn đã xác nhận" cho mọi voucher nhận từ đó.

Mỗi voucher luôn hiện nguồn, thời điểm cập nhật và nhãn xác minh. **DATA DEMO** chỉ có trong bản Debug, chỉ nạp khi bạn bấm nút, và không được biên dịch vào bản Release.

## Nối API chính thức sau này

```text
API của Shopee hoặc đối tác  <--(khóa bí mật)--  Backend của bạn  <--(HTTPS, không có khóa)--  App
```

1. Đăng ký và được duyệt. Đọc điều khoản xem có được hiển thị lại dữ liệu trong app không.
2. Dựng backend giữ khóa bí mật, gọi API theo lịch, trả JSON theo định dạng bên dưới. Backend chưa nằm trong repository này.
3. Trong app: **Nguồn dữ liệu**, bật nguồn, nhập địa chỉ `https://`. Không cần sửa code.
4. App đồng bộ khi bạn bấm cập nhật và mỗi 6 giờ khi có mạng, pin không yếu.

Không nhập API key vào ô địa chỉ. Địa chỉ được lưu dạng chữ thường trong máy.

## Định dạng JSON

Mẫu: [`samples/mau-nhap.json`](samples/mau-nhap.json). Gốc là `{"version": 1, "vouchers": [...]}` hoặc một danh sách trần.

`"complete": true` có nghĩa danh sách là đầy đủ. Voucher từng có trong nguồn mà nay vắng mặt sẽ chuyển sang **Không còn khả dụng**. Chỉ áp dụng cho nguồn mạng và khi không có dòng lỗi.

## Định dạng CSV

Mẫu: [`samples/mau-nhap.csv`](samples/mau-nhap.csv). Bảng mã UTF-8, dòng đầu là tên cột, phân cách bằng `,` hoặc `;`. Tên trường giống JSON.

| Trường | Ý nghĩa |
| --- | --- |
| `title`, `code` | Cần ít nhất một trong hai |
| `id` | ID của nguồn, giúp nhận ra cùng một voucher ở lần sau |
| `category` | `PLATFORM`, `SHOPEE`, `FREESHIP`, `FREESHIP_XTRA`, `SHOP`, `BRAND`, `INDUSTRY`, `BANK`, `LIVE`, `SPECIAL` |
| `discountType` | `PERCENT`, `FIXED`, `FREESHIP`, `COIN_CASHBACK`, `OTHER`. Bỏ trống thì app suy ra từ các trường khác |
| `discountPercent` | Từ 1 đến 100 |
| `discountAmount`, `maxDiscount`, `minOrder` | Số tiền, đơn vị đồng. Nhận cả `99k`, `1tr5`. `minOrder` là `0` nếu không yêu cầu |
| `startAt`, `endAt` | `2027-01-01T00:00:00+07:00`, `2027-01-01 00:00` hoặc `01/01/2027 00:00`. Không ghi múi giờ thì hiểu là giờ Việt Nam |
| `shop`, `industry`, `conditions` | Văn bản |
| `link` | Chỉ nhận `https://` thuộc `shopee.vn` hoặc `shp.ee`. Link khác bị bỏ |
| `unavailable` | `true` nếu nguồn báo đã hết hoặc bị thu hồi |

Giới hạn: 5 MB và 5.000 voucher mỗi lần. Dòng lỗi bị bỏ qua và được liệt kê, các dòng còn lại vẫn nhập.

## Xử lý trùng

Hai bản ghi là một voucher khi cùng nguồn và cùng `id`; hoặc cùng mã, cùng shop và thời hạn giao nhau; hoặc không có mã nhưng mọi thông tin giống nhau. Khi gộp, nguồn đáng tin hơn được ghi đè, nguồn kém tin hơn chỉ điền vào chỗ trống. Thứ tự tin cậy: Shopee, đối tác, bạn tự nhập, công khai và file.
