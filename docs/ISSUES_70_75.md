# Issues #70–#75: dữ liệu có nguồn và giao diện quản lý

## Thay đổi

| Issue | Kết quả |
|---|---|
| #70 | 8 sản phẩm khô/gia vị dùng tên, thương hiệu, quy cách thật; ảnh đúng bao bì; nút mở nguồn trong chi tiết. Giữ nguyên dữ liệu thịt/cá. |
| #71 | “Sạp hôm nay” ưu tiên ảnh bìa/logo người bán, sau đó ảnh chụp sạp tham khảo riêng từng sạp. Khung ảnh thống nhất, FIT_CENTER giữ nguyên tỷ lệ và nội dung. |
| #72 | Đăng xuất gian hàng màu đỏ tương phản, ở đáy màn hình, có xác nhận; giữ các thẻ quản lý. |
| #73 | Tài xế có thẻ Hồ sơ/Lịch sử/Thu nhập riêng, trạng thái online/offline, đăng xuất cố định ở đáy; lịch sử và thu nhập dùng chuyến thực tế của tài khoản. Yêu cầu mới này thay yêu cầu cũ #41 về vị trí đăng xuất. |
| #74 | Khách hàng và tài xế dùng chung hàng ảnh đại diện/nút đổi ảnh, căn lề thống nhất; avatar tài xế lưu trên PostgreSQL, tương thích hồ sơ cũ 3 trường. |
| #75 | Admin có 4 thẻ số liệu, 6 thẻ chức năng với icon/mô tả, đơn gần đây có trạng thái và chi tiết, đăng xuất ở đáy. |

## Nguồn dữ liệu và giới hạn

- Manifest đầy đủ: `app/src/main/assets/catalog_sources.json`, được công bố qua `GET /v1/catalog`. Manifest ghi URL nguồn, tác giả/giấy phép ảnh sạp, ngày truy xuất, kích thước và SHA-256 của 16 ảnh.
- 8 sản phẩm: gạo ST25 Neptune 5 kg; Hảo Hảo tôm chua cay 75 g; đậu xanh Việt San 500 g; nấm đông cô Việt San 50 g; nước mắm Nam Ngư 900 ml; muối Basalco 500 g; đường mía Biên Hòa 1 kg; dầu đậu nành Simply 1 lít. Đối chiếu tên và ảnh ở trang sản phẩm của nhà sản xuất/nhà bán lẻ được liên kết trong manifest.
- Giá là **giá khởi tạo có thể chỉnh sửa**, không phải báo giá trực tiếp của các trang nguồn. UI ghi rõ nếu sạp chưa cập nhật giá trong ngày. Không tự suy diễn xuất xứ rau quả chưa xác minh.
- Ảnh sạp trên Wikimedia Commons là ảnh chụp thật, **không khẳng định là ảnh của các sạp minh họa trong app**. UI ghi “Ảnh tham khảo”; phần xem sạp có tên tác giả, giấy phép và liên kết nguồn. Không dùng ảnh sản phẩm làm ảnh đại diện sạp. Người bán tải ảnh bìa của mình sẽ được ưu tiên.
- Giữ nguyên ảnh gốc đã tải, không tạo ảnh AI hoặc xóa watermark. Thương hiệu/ảnh bao bì thuộc chủ sở hữu tại trang nguồn; không tuyên bố có giấy phép mở cho ảnh bao bì.
- Chỉ nâng cấp dữ liệu khởi tạo chưa chỉnh sửa ở S04/S08; không ghi đè dữ liệu sạp đã cập nhật hoặc snapshot đơn hàng cũ.
- Avatar tài xế chỉ chủ ảnh được gắn vào hồ sơ. API không trả hồ sơ/đường dẫn avatar của tài xế khác cho người dùng thường; ảnh riêng vẫn cần xác thực. Ảnh danh mục công khai được tách khỏi `/v1/media`.
- SMS vẫn ở chế độ demo. Ví vẫn dùng tiền thử nghiệm, chưa tích hợp ngân hàng/QR thật (#43).

## Kiểm thử

- 40 unit test: 0 lỗi; có kiểm tra danh tính/đơn vị/giá sản phẩm, bảo toàn thịt/cá và merchant edits, snapshot cũ, ảnh bìa người bán ưu tiên, avatar tài xế và ảnh sạp không trùng.
- 24 API test trên stack riêng `grocergo-test`/18088: 11 integration, 11 issue trước, 2 nhóm regression mới. Có kiểm tra toàn bộ 16 ảnh bằng SHA-256, đường dẫn không tồn tại/traversal, ảnh riêng và quyền sở hữu, hồ sơ tài xế 3/4 trường.
- Kiểm tra khởi động lại API/PostgreSQL và backup/restore/checksum thành công.
- Android: assembleDebug, testDebugUnitTest, lintDebug. Ảnh UI ở cấu hình thường và 360×640 dp, font 130%; bao gồm 38 route và chi tiết 8 sản phẩm mới, lịch sử/thu nhập.
- Trong quá trình kiểm tra đã sửa lỗi mở tab lịch sử tài xế bị null container và lỗi snapshot API trả nhầm hồ sơ mặc định T01 cho tài xế khác.

Build và kiểm tra UI: `tools/ui/capture.sh <output-dir> emulator-5588` với ANDROID_HOME được cấu hình; chỉ chạy trên emulator kiểm thử. Kiểm tra API theo backend/tests, tuyệt đối không chạy bộ test tạo dữ liệu lên production.
