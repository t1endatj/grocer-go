# GrocerGo — Ứng dụng Đi Chợ Hộ

> Bản `1.1-server` sử dụng Backend Java 21 REST API + PostgreSQL 16 tự host tại
> `https://grocer.caohoangphuc.id.vn`, xác thực OTP demo `123456` (chỉ bật khi `DEMO_OTP_ENABLED=true`).
> Xem [hướng dẫn backend và kiểm thử](backend/README.md). Các tài liệu thiết kế Firebase cũ
> đã được lưu trữ trong `docs/legacy/` và không còn sử dụng trong phiên bản hiện tại.

**GrocerGo** là ứng dụng di động trên nền tảng Android kết nối các tiểu thương tại chợ truyền thống và siêu thị với người tiêu dùng bận rộn có nhu cầu mua thực phẩm tươi sống, nguyên liệu chưa chế biến.

Khác với mô hình chọn từng cửa hàng riêng lẻ, khách hàng trên **GrocerGo** chỉ cần **chọn sản phẩm theo nhu cầu** (thịt, cá, rau củ, gia vị, đồ khô...). Hệ thống tự động phân bổ từng món về các gian hàng phù hợp trong khu vực, gom tối đa 3 điểm lấy vào **1 đơn – 1 chuyến giao tận bếp**, tính phí giao hàng theo quãng đường thực tế và quyết toán minh bạch theo số cân thực tế.

---

## 1. Thành viên thực hiện & Phân công nhiệm vụ

| STT | Họ và tên | Phần phụ trách chính | Số UC | UC đảm nhiệm |
| :-: | :--- | :--- | :---: | :--- |
| 1 | **Nguyễn Tiến Đạt** | Xác thực tài khoản (SĐT/OTP/phiên API), Tài khoản & Ví nội bộ, Giao diện Mua hàng & Giỏ hàng, Quản lý sản phẩm Gian hàng & Luồng Tài xế | **6** | `UC01`, `UC02`, `UC04`, `UC08`, `UC10`, `UC11` |
| 2 | **Cao Hoàng Phúc** | Bản đồ OpenStreetMap, Haversine × 1,3, Đặt đơn, Xử lý đơn con, Thuật toán phân đơn, Quyết toán & Backend Java/PostgreSQL | **5** | `UC03`, `UC09`, `UC15`, `UC16`, `UC17` |
| 3 | **Phan Thị Thùy Linh** | Dịch vụ ảnh dùng chung, Giao diện Đơn hàng (Theo dõi, Biên nhận, Đánh giá, Khiếu nại), Quản trị hệ thống (Admin), Phân quyền/Bảo mật API & Kiểm thử nghiệp vụ (QA) | **6** | `UC05`, `UC06`, `UC07`, `UC12`, `UC13`, `UC14` |
| | **Tổng cộng** | | **17 UC** | **`UC01` – `UC17`** |

---

## 2. Các vai trò trong hệ thống

1. **Khách hàng**
   - Duyệt sản phẩm khả dụng theo khu vực giao hàng, thêm giỏ hàng kèm số lượng và ghi chú cho từng món.
   - Chọn địa chỉ nhận hàng trên bản đồ OpenStreetMap, chọn ngày/khung giờ giao và quy tắc xử lý khi hết hàng.
   - Nạp tiền vào ví nội bộ ảo, theo dõi tiến độ từng món và xem ảnh đồng hồ cân theo thời gian thực.
   - Đánh giá gian hàng và tài xế sau khi hoàn tất đơn; gửi khiếu nại kèm ảnh nếu hàng lỗi.
2. **Người bán (Gian hàng đối tác)**
   - Đăng ký gian hàng (tên chợ, số sạp, vị trí tọa độ sạp trên bản đồ) và chờ Admin phê duyệt.
   - Quản lý danh mục sản phẩm, đơn giá, đơn vị bán và trạng thái còn hàng.
   - Nhận đơn con, xem ghi chú của khách, xác nhận tình trạng hàng, cân thực tế và nhập số cân + giá thực tế kèm ảnh đồng hồ cân.
3. **Tài xế giao hàng**
   - Đăng ký tài khoản tài xế và chờ Admin phê duyệt.
   - Xem danh sách chuyến chờ, nhận chuyến, di chuyển theo lộ trình nhiều điểm dừng, đối chiếu từng món tại sạp và chụp ảnh bàn giao cho khách.
4. **Quản trị viên (Admin)**
   - Phê duyệt hoặc từ chối hồ sơ đăng ký mới của gian hàng và tài xế.
   - Cấu hình tham số vận hành trên một màn hình tập trung: bán kính phục vụ, bảng phí giao hàng, tỷ lệ hoa hồng, khung giờ giao và giờ chốt đơn.
   - Xét duyệt khiếu nại và thực hiện hoàn tiền cho khách hàng.

---

## 3. Quy trình & Quy tắc nghiệp vụ cốt lõi

### 3.1. Luồng xử lý một đơn hàng
1. **Khách lên đơn theo sản phẩm:** Chọn món, nhập số lượng và ghi chú từng món, chọn tọa độ giao trên OpenStreetMap, ngày và khung giờ giao, cài đặt luật *"Nếu hết hàng"* (hủy món hoặc chuyển sạp khác tối đa 1 lần). Hệ thống hiển thị giá ước tính trung bình trong khu vực và **tạm giữ 115% tiền hàng (kèm sơ chế) và 100% phí ship** trong ví nội bộ ảo.
2. **Phân đơn & Chuẩn bị hàng:** Hệ thống tự gán từng món về tối đa **3 gian hàng** đủ điều kiện và tách thành các **đơn con** độc lập. Người bán xác nhận còn/hết hàng, cân hàng, nhập số cân và giá thực tế kèm ảnh đồng hồ cân rồi bấm *"Đã chuẩn bị xong"*.
3. **Lấy hàng & Giao tận bếp:** Khi các đơn con hoàn tất chuẩn bị, hệ thống tạo chuyến giao. Tài xế nhận chuyến, đi từ điểm lấy gần nhất đến các điểm tiếp theo rồi tới nhà khách, tick đối chiếu từng món và chụp ảnh bàn giao khi bấm *"Đã giao"*.
4. **Quyết toán, Hoàn tiền thừa & Đánh giá:** Hệ thống tính tổng thực thu theo số cân và giá thực tế, **hoàn ngay phần tiền thừa** so với khoản tạm giữ 115% về ví khách, đồng thời cộng doanh thu cho từng gian hàng sau khi trừ hoa hồng. Khách hàng chấm 1–5 sao kèm nhận xét cho từng gian hàng và tài xế.

> **Chuỗi trạng thái đơn hàng:**
> `Đã đặt` → `Đang phân đơn` → `Đang chuẩn bị` → `Chờ tài xế` → `Đang giao` → `Hoàn tất` *(hoặc `Hủy`)*

### 3.2. Khu vực phục vụ & Công thức phí giao hàng
- **Đồ tươi sống (thịt, cá, rau củ):** Gian hàng phải nằm trong bán kính phục vụ `R` tính từ nhà khách (do Admin cấu hình, gợi ý `4 km`). Món ngoài khu vực không hiển thị.
- **Đồ khô, đồ hộp (siêu thị):** Không áp dụng giới hạn bán kính `R` hay `area.dryRadius`; hệ thống chọn cửa hàng còn hàng gần nhà khách nhất và tính phí ship theo khoảng cách thực tế (`Haversine × 1,3`).
- **Màn hình "Chưa hỗ trợ giao hàng":** Chỉ hiển thị khi khu vực không có sạp nào đang mở phục vụ cả đồ tươi lẫn đồ khô.
- **Khoảng cách lộ trình:** Tính theo công thức **`Haversine × 1,3`**, đi lần lượt qua các điểm lấy hàng gần nhất trước rồi đến nhà khách.
- **Công thức phí ship:**
  ```text
  Phí ship = Phí cơ bản (cho số km đầu) + Phí theo km vượt + Phụ phí mỗi điểm dừng thêm
  ```
  *(Ví dụ tham khảo: `15.000đ` cho 2 km đầu + `4.000đ`/km vượt + `3.000đ`/điểm dừng thêm; hiển thị kèm số km và số điểm dừng trước khi đặt).*

### 3.3. Quy tắc tự động chọn sạp cho từng món
Áp dụng cho đồ tươi sống theo thứ tự ưu tiên:
1. **Lọc cứng:** Sạp còn hàng, nằm trong bán kính `R`, và đơn giá không vượt quá **120%** giá ước tính khu vực.
2. **Lọc sao:** Giữ các sạp có điểm đánh giá từ **4.0 sao** trở lên *(nếu không có sạp nào đạt thì bỏ lọc và chọn sạp có điểm sao cao nhất)*.
3. **Gom điểm dừng:** Ưu tiên sạp đã được chọn cho món khác trong cùng đơn hàng.
4. **Khoảng cách gần nhất:** Chọn sạp gần nhà khách nhất *(nếu hai sạp chênh nhau dưới `0,5 km` thì chọn sạp có điểm sao cao hơn)*.
5. **Giới hạn tối đa 3 sạp/đơn:** Nếu đơn phát sinh trên 3 sạp, hệ thống giữ lại 3 sạp có nhiều món nhất và chuyển các món còn lại sang 3 sạp đó nếu có hàng; nếu không có thì hủy món và hoàn tiền tương ứng.

### 3.4. Quy định khung giờ giao hàng
- Khách hàng chọn ngày giao từ **hôm nay đến tối đa 2 ngày tới**; các khung đã quá giờ chốt hiển thị màu xám và không cho chọn.
- **Giỏ có đồ tươi (bao gồm giỏ hỗn hợp tươi + khô):** Chỉ mở các khung giờ buổi sáng theo cấu hình của Admin *(ví dụ: `08:30 – 10:00` chốt lúc `07:30`; `10:30 – 12:00` chốt lúc `08:30`)*.
- **Giỏ thuần đồ khô:** Gồm 6 khung cố định mỗi 2 giờ (`09:00 – 11:00`, `11:00 – 13:00`, `13:00 – 15:00`, `15:00 – 17:00`, `17:00 – 19:00`, `19:00 – 21:00`), cố định theo tài liệu (không chỉnh sửa trong cấu hình Admin), cho phép chọn các khung còn cách thời điểm bắt đầu ít nhất **60 phút**.

### 3.5. Minh bạch cân thực tế, Khiếu nại & Tính điểm sao
- **Tạm giữ & Dung sai cân thực tế:**
  - Mức tạm giữ **115%** được tính trên giá trị đơn sau khi đã xác định sạp dự kiến, bảo đảm luôn đủ dự phòng cho mức lệch cân thực tế.
  - Với **hàng bán theo cân (`kg`/`g`)**: cho phép lệch tối đa **±10%** so với khối lượng khách đặt, đơn giá khóa theo giá niêm yết của sạp lúc đặt (`Tiền thực tế = Cân thực tế × Đơn giá niêm yết`) và bắt buộc đính kèm **ảnh đồng hồ cân**. Nếu lệch quá ±10% hoặc vượt số tiền tạm giữ, app từ chối số nhập để người bán nhập lại hoặc báo hết hàng.
  - Với **hàng đóng gói / đếm cái (`gói`, `chai`, `mớ`, `con`)**: người bán xác nhận đúng số lượng đặt, không bắt buộc cân theo gram.
- **Khiếu nại & Hoàn tiền 100%:** Trong vòng **2 giờ** sau khi đơn giao thành công, khách có thể gửi ảnh và lý do khiếu nại (dập nát, sai món, thiếu hàng). Admin đối chiếu ảnh đồng hồ cân của sạp và ảnh bàn giao của tài xế để xét duyệt hoàn tiền 100% về ví khách và khấu trừ vào số dư gian hàng vi phạm *(cho phép số dư gian hàng ghi âm để khấu trừ ở các đơn kế tiếp nếu ví sạp tạm không đủ)*.
- **Công thức điểm sao gian hàng** *(mỗi đơn hoàn tất đánh giá 1 lần)*:
  ```text
  Điểm sao gian hàng = (20 + Tổng số sao nhận được) / (5 + Số lượt đánh giá)
  ```

### 3.6. Quy ước xử lý tình huống biên, Toàn vẹn dữ liệu & Bảo mật
- **Chuyển sạp khi hết hàng & Phí ship:** Khi chuyển món sang sạp khác (tối đa 1 lần), hệ thống ưu tiên sạp còn lại đang có trong đơn và bảo đảm tổng số điểm dừng **không vượt quá 3 sạp**. Sạp thay thế bị giới hạn đơn giá trong phạm vi **115% mức tạm giữ của dòng** (`lineHoldLimit`) để đảm bảo không vượt số tiền đã tạm giữ của khách (khác với mức **120%** dùng khi so sánh/lọc sạp ban đầu lúc đặt đơn). Phí ship **không tăng thêm** đối với khách nếu sạp thay thế xa hơn; nếu giảm điểm dừng thì tính giảm phí ship khi quyết toán; nếu toàn bộ món bị hủy thì đơn chuyển `Hủy` và **hoàn 100% tạm giữ**.
- **Chuyển trạng thái sang `Chờ tài xế`:** Chỉ phát chuyến khi **toàn bộ đơn con còn hiệu lực** của đơn đã bấm *"Đã chuẩn bị xong"* (cần kiểm tra lại điều kiện này ngay khi có món bị hủy do hết hàng để tránh treo đơn).
- **Đổi địa chỉ trước khi đặt (`UC03`):** Mỗi khi khách thay đổi địa chỉ giao hàng, hệ thống kiểm tra lại bán kính `R` cho toàn bộ giỏ hàng và cảnh báo các món không thể giao tại địa chỉ mới.
- **Điều phối tài xế (`UC10`, `UC11`):**
  - Danh sách chuyến chờ hiển thị đầy đủ số điểm lấy, tổng km, khung giờ giao và phí giao hàng trước khi tài xế nhận.
  - Mỗi tài xế chỉ nhận **tối đa 1 chuyến đang thực hiện** tại một thời điểm.
  - Bắt buộc dùng **PostgreSQL Transaction (`SELECT ... FOR UPDATE` / serializable row locking)** ở backend (`Server.java`) khi nhận chuyến, đặt đơn và duyệt hoàn tiền để tránh race condition.
- **Lưu bản sao (Snapshot) vào đơn hàng:** Khi tạo đơn, lưu cố định bản sao `tên món, đơn vị, đơn giá, bảng phí ship, % hoa hồng` vào bản ghi đơn hàng (`order_records`) để việc người bán sửa giá (`UC08`) hoặc Admin đổi cấu hình (`UC13`) không làm sai lệch các đơn đang chạy hay biên nhận cũ.
- **Hủy đơn & Phạm vi đồ án:** Khách được hủy đơn (hoàn 100% tạm giữ) khi đơn còn ở trạng thái `Đã đặt`; trường hợp đơn bị treo quá giờ giao do Admin hủy và hoàn tiền. Trong phạm vi đồ án, giả định khách nhận hàng đúng khung giờ đã chọn.
- **Phân quyền dữ liệu & Bảo mật OTP:** Kiểm soát quyền truy cập ở tầng backend API (`Server.java`) theo token phiên và `role` (chỉ `Admin` được sửa cấu hình và duyệt đối tác; `Seller` chỉ thấy đơn đã phát chuyến và dữ liệu thuộc gian hàng mình; `Driver` chỉ thấy chuyến chờ hoặc chuyến đang giao của mình). OTP demo (`123456`) chỉ được chấp nhận khi biến môi trường `DEMO_OTP_ENABLED=true` (dùng khi demo/test) và tắt mặc định ở production (`release`).

### 3.7. Quy tắc nghiệp vụ và khác biệt so với tài liệu mô tả
- **Công thức tạm giữ & quy tắc làm tròn:**
  - `Tạm giữ = ceil(115% × (tiền hàng + tiền sơ chế)) + 100% phí ship`.
  - Khoảng cách (`Haversine × 1,3`) làm tròn tới `0,1 km` (`tenths`).
  - Tiền hàng, hoa hồng và phí làm tròn `half-up`; tiền tạm giữ làm tròn `ceil` (lên nguyên đồng).
- **Giới hạn 3 gian hàng:** Cả siêu thị/cửa hàng đồ khô lẫn sạp đồ tươi đều tính chung vào giới hạn tối đa **3 gian hàng/đơn** (`DemoStore.planOrder`).
- **Thứ tự tuyến giao (`MarketData.orderedShops`):** Bắt đầu từ sạp gần nhà khách nhất, các điểm tiếp theo chọn sạp gần điểm vừa ghé nhất, điểm cuối cùng là nhà khách.
- **Trần giá 120% / 115% (`DemoStore.chooseOffer`):** Phân đơn ban đầu áp trần giá **120%** so với giá ước tính; khi chuyển sạp do hết hàng áp trần **115%** theo tiền tạm giữ của dòng (`lineHoldLimit`) để đảm bảo không vượt số tiền đã tạm giữ của khách.
- **Hoa hồng mặc định & snapshot đơn hàng:** Tỷ lệ hoa hồng mặc định trong `FeePolicy.DEFAULT` là **5%** (Admin có thể cấu hình lại). Đơn hàng đã đặt giữ nguyên snapshot `FeePolicy` (hoa hồng và biểu phí) tại thời điểm đặt.
- **Công thức điểm sao gian hàng:** `(20 + tổng số sao) / (5 + số lượt đánh giá)`. Một đánh giá 1 sao đưa gian hàng mới từ `4.0` xuống `3.5`, khiến gian hàng bị loại khỏi bước lọc sao (`>= 4.0`) nếu còn gian hàng khác đạt ít nhất `4.0`.
- **Trạng thái `COLLECTING`:** Màn hình Tài xế và Admin hiển thị nhãn `"Gom món"` (`Stage.COLLECTING.label`); màn hình Khách hàng gộp bước `COLLECTING` và `DELIVERING` vào trạng thái hiển thị `"Đang giao"` (`trackingStep = 4`).
- **Kiến trúc đồng bộ:** Sử dụng REST API (`Server.java`) + PostgreSQL + HTTP polling mỗi **4 giây** thay cho Firestore snapshot listener.
- **Hủy đơn của khách:** Chỉ được phép khi đơn đang ở trạng thái `PLACED` (`!dispatchStarted`, trong khoảng 15 giây trước khi hệ thống bắt đầu phân đơn).
- **Khung giờ giao hàng:** 6 khung đồ khô (`09:00 – 11:00` đến `19:00 – 21:00`, chốt trước 60 phút) cố định theo tài liệu; 2 khung sáng đồ tươi mặc định là `08:30 – 10:00` (chốt `07:30`) và `10:30 – 12:00` (chốt `08:30`), Admin có thể chỉnh sửa.

---

## 4. Danh sách Use Case (`UC01` – `UC17`)

| Mã | Use Case | Tác nhân | Phụ trách | Mô tả ngắn |
| :-: | :--- | :--- | :--- | :--- |
| `UC01` | Đăng ký / đăng nhập | Khách, Người bán, Tài xế, Admin | Nguyễn Tiến Đạt | Tạo tài khoản, chọn vai trò; Người bán nhập chợ, số sạp, vị trí bản đồ; Người bán & Tài xế chờ Admin duyệt |
| `UC02` | Duyệt sản phẩm và giỏ hàng | Khách | Nguyễn Tiến Đạt | Xem sản phẩm giao được tại địa chỉ theo danh mục, thêm vào giỏ kèm số lượng và ghi chú từng món |
| `UC03` | Đặt đơn | Khách | Cao Hoàng Phúc | Chọn địa chỉ trên OSM, ngày & khung giờ, luật hết hàng, xem phí ship, tạm giữ 115% số dư ví ảo |
| `UC04` | Nạp tiền vào ví | Khách | Nguyễn Tiến Đạt | Cộng thêm số dư vào ví nội bộ ảo |
| `UC05` | Theo dõi đơn | Khách | Phan Thị Thùy Linh | Theo dõi realtime trạng thái từng món, gian hàng phụ trách, đối chiếu cân, ảnh đồng hồ cân & biên nhận |
| `UC06` | Đánh giá đơn hàng | Khách | Phan Thị Thùy Linh | Chấm 1–5 sao kèm nhận xét ngắn (và ảnh minh họa tùy chọn) cho từng gian hàng và tài xế; cập nhật điểm sao |
| `UC07` | Gửi khiếu nại | Khách | Phan Thị Thùy Linh | Gửi ảnh và lý do khiếu nại trong vòng 2 giờ sau khi nhận hàng |
| `UC08` | Quản lý sản phẩm | Người bán | Nguyễn Tiến Đạt | Thêm, sửa sản phẩm, đơn giá, đơn vị bán, tồn kho theo ngày (`SaleDay`) và bật/tắt trạng thái còn hàng |
| `UC09` | Xử lý đơn con | Người bán | Cao Hoàng Phúc | Xem ghi chú khách, xác nhận còn/hết hàng, nhập cân & giá thực tế kèm ảnh cân (ràng buộc ±10% và trần tạm giữ) |
| `UC10` | Xem và nhận chuyến | Tài xế | Nguyễn Tiến Đạt | Xem danh sách các chuyến đang ở trạng thái chờ và bấm nhận chuyến |
| `UC11` | Thực hiện chuyến giao | Tài xế | Nguyễn Tiến Đạt | Đi theo tuyến điểm lấy, tick đối chiếu từng món, chụp ảnh bàn giao và xác nhận đã giao |
| `UC12` | Duyệt gian hàng và tài xế | Admin | Phan Thị Thùy Linh | Phê duyệt hoặc từ chối hồ sơ đăng ký mới của người bán và tài xế |
| `UC13` | Cấu hình hệ thống | Admin | Phan Thị Thùy Linh | Chỉnh bán kính phục vụ, bảng phí ship, % hoa hồng, khung giờ giao và giờ chốt đơn |
| `UC14` | Duyệt khiếu nại và hoàn tiền | Admin | Phan Thị Thùy Linh | Xem bằng chứng ảnh và lý do, duyệt hoàn tiền về ví khách, trừ số dư sạp lỗi và đối soát, ghi nhận chi trả gian hàng |
| `UC15` | Phân đơn và gom chuyến | Hệ thống | Cao Hoàng Phúc | Tự động chọn sạp theo quy tắc lọc cứng, lọc sao, gom điểm dừng (tối đa 3 sạp), chia đơn con & gom chuyến |
| `UC16` | Tính phí ship | Hệ thống | Cao Hoàng Phúc | Sắp xếp tuyến lấy hàng, tính quãng đường `Haversine × 1,3`, tính phí ship và hiển thị chi tiết lý do |
| `UC17` | Quyết toán và hoàn tiền thừa | Hệ thống | Cao Hoàng Phúc | Tính tiền theo cân & giá thực tế, hoàn tiền dư về ví khách, cộng tiền gian hàng sau khi trừ hoa hồng |

---

## 5. Công nghệ & Cấu trúc thư mục

### Công nghệ sử dụng
- **Ứng dụng Android:** Java 11, Android SDK (`minSdk 24`), giao diện XML Native.
- **Backend REST API:** Java 21 HTTP API (`com.sun.net.httpserver`, Maven), dùng chung logic domain với Android qua `backend/prepare.py`.
- **Cơ sở dữ liệu & Đồng bộ:** PostgreSQL 16 (7 bảng, transaction + `SELECT ... FOR UPDATE`, idempotency `command_receipts`), đồng bộ trạng thái qua HTTP polling 4 giây kèm `serverTime`.
- **Bản đồ & Định vị:** OpenStreetMap (`osmdroid`), công thức khoảng cách `Haversine × 1,3`.
- **Lưu trữ hình ảnh:** Dịch vụ ảnh dùng chung (`POST /v1/media`, `GET /v1/media/{id}` có phân quyền ACL) phục vụ ảnh đồng hồ cân, ảnh bàn giao, ảnh đánh giá và ảnh khiếu nại.

### Sơ đồ Kiến trúc, CSDL & Nghiệp vụ
- **Kiến trúc hệ thống:** [architecture.md](docs/diagrams/architecture.md)
  ![Kiến trúc hệ thống](docs/diagrams/img/architecture-1.png)
- **ERD (PostgreSQL 16):** [erd.md](docs/diagrams/erd.md)
  ![ERD PostgreSQL](docs/diagrams/img/erd-1.png)
- **Use Case (UC01–UC17):** [use-cases.md](docs/diagrams/use-cases.md)
  ![Use Case Diagram](docs/diagrams/img/use-cases-1.png)
- **Trạng thái đơn hàng:** [order-state.md](docs/diagrams/order-state.md)
  ![Sơ đồ trạng thái đơn hàng](docs/diagrams/img/order-state-1.png)
- **Luồng nghiệp vụ chính:** [business-flow.md](docs/diagrams/business-flow.md)
  ![Luồng nghiệp vụ chính](docs/diagrams/img/business-flow-1.png)
- **Sequence Diagrams (Đặt đơn, Quyết toán, Khiếu nại):** [sequences.md](docs/diagrams/sequences.md)
  ![Sequence Diagram Khiếu nại & Hoàn tiền](docs/diagrams/img/sequences-3.png)

### Hướng dẫn chạy Backend, PostgreSQL & Kiểm thử
- **Khởi chạy Backend + PostgreSQL (cổng 18088 cho test/emulator, bật OTP demo):**
  ```bash
  python3 backend/build.py build --stage test
  API_JAR=./runtime/test.jar API_PORT=18088 DEMO_OTP_ENABLED=true DB_PASSWORD=<password> \
    docker compose -p grocergo-test -f backend/compose.yml up -d
  ```
  - Android Emulator (`debug`) kết nối mặc định tới `http://10.0.2.2:18088`.
  - Biến môi trường `DEMO_OTP_ENABLED=false` (mặc định production) sẽ từ chối OTP mẫu `123456`.
- **Chạy Android Unit Tests:**
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- **Chạy Backend Maven Tests (`ServerAuthMatrixTest`, `ServerConcurrencyTest`):**
  ```bash
  python3 backend/build.py build --stage test
  ```
- **Chạy Integration Test trên PostgreSQL thật:**
  ```bash
  python3 backend/tests/integration.py -v
  ```
### Cấu trúc mã nguồn chính
```text
grocer-go/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/grocergo/
│   │   │   ├── MainActivity.java                      # Điều phối điều hướng chính theo vai trò & polling 4s
│   │   │   ├── model/
│   │   │   │   └── MarketData.java                    # Thực thể dữ liệu & trạng thái đơn hàng
│   │   │   ├── data/
│   │   │   │   ├── AdminStore.java                    # Kho cấu hình & hồ sơ đối tác quản trị
│   │   │   │   ├── DeliveryWindows.java               # Quản lý khung giờ giao & giờ chốt đơn
│   │   │   │   ├── DemoAccounts.java                  # Dữ liệu tài khoản & xác thực demo
│   │   │   │   ├── DemoOffers.java                    # Danh sách mặt hàng chào bán theo sạp & khu vực
│   │   │   │   ├── DemoOrderJson.java                 # Tuần tự hóa/giải tuần tự JSON đơn hàng
│   │   │   │   ├── DemoOrders.java                    # Quản lý vòng đời đơn, đơn con, chuyến & đánh giá
│   │   │   │   ├── DemoStore.java                     # Kho dữ liệu ứng dụng (đồng bộ qua Backend API)
│   │   │   │   ├── DemoWallet.java                    # Quản lý ví nội bộ, tạm giữ & sổ giao dịch
│   │   │   │   ├── OperationalAlerts.java             # Cảnh báo vận hành theo bằng chứng cho Admin
│   │   │   │   ├── ReferenceCatalog.java              # Danh mục sản phẩm chuẩn tham chiếu
│   │   │   │   ├── ReferenceShops.java                # Danh sách gian hàng/siêu thị mẫu tham chiếu
│   │   │   │   ├── RemoteActions.java                 # Client gọi Backend REST API & đồng bộ serverTime
│   │   │   │   └── SaleDay.java                       # Quản lý ngày mở bán (Hôm nay / +1 / +2)
│   │   │   ├── service/
│   │   │   │   ├── Money.java                         # Tập trung quy tắc tính & làm tròn tiền tệ
│   │   │   │   ├── OrderDispatchService.java          # Phân đơn, lọc sạp & gom chuyến (UC15)
│   │   │   │   ├── ShippingCalculator.java            # Haversine × 1,3 & tính phí ship (UC16)
│   │   │   │   ├── SubOrderService.java               # Dung sai cân ±10% & chuyển sạp (UC09)
│   │   │   │   ├── SettlementService.java             # Quyết toán, hoàn dư & trừ hoa hồng (UC17)
│   │   │   │   ├── WalletComplaintService.java        # Nạp ví, khiếu nại trong 2h & hoàn tiền (UC04, UC07, UC14)
│   │   │   │   ├── ImageUploadService.java            # Dịch vụ upload ảnh dùng chung
│   │   │   │   ├── ImageStorageProvider.java          # Giao diện lưu trữ ảnh trừu tượng
│   │   │   │   ├── ServerImageStorageProvider.java    # Upload ảnh lên Backend /v1/media
│   │   │   │   ├── LocalImageStorageProvider.java     # Lưu trữ ảnh cục bộ (debug/offline)
│   │   │   │   ├── CloudinaryImageStorageProvider.java# Provider mở rộng Cloudinary
│   │   │   │   └── ImageCategory.java                 # Phân loại ảnh (cân, bàn giao, đánh giá, khiếu nại)
│   │   │   ├── ui/
│   │   │   │   ├── auth/
│   │   │   │   │   ├── AuthScreens.java               # Đăng nhập & OTP (UC01)
│   │   │   │   │   └── RegistrationScreen.java        # Đăng ký tài khoản theo vai trò (UC01)
│   │   │   │   ├── customer/
│   │   │   │   │   ├── WelcomeScreen.java             # Màn hình chào mừng
│   │   │   │   │   ├── ShopScreen.java                # Duyệt món theo khu vực & danh mục (UC02)
│   │   │   │   │   ├── CartScreen.java                # Giỏ hàng, khung giờ & đặt đơn (UC02, UC03)
│   │   │   │   │   ├── OrderScreens.java              # Theo dõi đơn, biên nhận, đánh giá & khiếu nại (UC05–UC07)
│   │   │   │   │   ├── AccountScreens.java            # Tài khoản, địa chỉ & ví nội bộ (UC03, UC04)
│   │   │   │   │   ├── DailyShops.java                # Lọc gian hàng mở bán theo ngày
│   │   │   │   │   └── PurchaseAmount.java            # Nhập khối lượng / số lượng mua linh hoạt
│   │   │   │   ├── seller/
│   │   │   │   │   └── SellerScreens.java             # Quản lý sản phẩm theo ngày & xử lý đơn con (UC08, UC09)
│   │   │   │   ├── driver/
│   │   │   │   │   └── DriverScreens.java             # Danh sách chuyến chờ, lộ trình lấy & bàn giao (UC10, UC11)
│   │   │   │   ├── admin/
│   │   │   │   │   └── AdminScreens.java              # Duyệt đối tác, cấu hình, khiếu nại & chi trả (UC12–UC14)
│   │   │   │   ├── map/
│   │   │   │   │   ├── OsmMapPicker.java              # Chọn tọa độ trên OpenStreetMap (UC01, UC03)
│   │   │   │   │   └── AddressLookup.java             # Tra cứu địa chỉ từ tọa độ
│   │   │   │   └── common/
│   │   │   │       ├── MarketViews.java               # Các thành phần UI dùng chung
│   │   │   │       ├── TabDock.java                   # Thanh điều hướng chuyển tab
│   │   │   │       ├── OrderPhotos.java               # Hiển thị ảnh minh chứng đơn hàng
│   │   │   │       ├── OrderPhotoPicker.java          # Chọn/chụp ảnh minh chứng
│   │   │   │       └── OrderPhotoProvider.java        # FileProvider cho ảnh chụp
│   │   │   └── util/
│   │   │       └── Formatters.java                    # Định dạng tiền tệ, khối lượng & chuẩn hóa chuỗi
│   │   ├── res/                                       # Tài nguyên layout XML, drawable, màu sắc & theme
│   │   └── AndroidManifest.xml
│   └── build.gradle
├── backend/
│   ├── src/                                           # Server.java & Maven tests (AuthMatrix, Concurrency)
│   ├── migrations/                                    # 001_initial.sql, 002_profile_product_media.sql, 003_media_fingerprint.sql
│   ├── tests/                                         # integration.py, qa_round4_api.py, test_prepare_utf8.py, ...
│   ├── compose.yml                                    # Docker Compose PostgreSQL 16 + API
│   ├── build.py                                       # Script build/test backend
│   ├── prepare.py                                     # Chia sẻ mã nguồn domain Java từ app/ sang backend/
│   └── pom.xml
├── docs/
│   ├── diagrams/                                      # Sơ đồ Mermaid & PNG (kiến trúc, ERD, UC, luồng, sequence)
│   ├── QA_MASTER_AUDIT_REPORT.md                      # Báo cáo kiểm toán tổng thể F1–F5 & 17 UC
│   ├── QA_ROUND5_REPORT.md                            # Báo cáo kiểm thử QA vòng 5
│   └── legacy/                                        # Tài liệu thiết kế Firebase cũ (không dùng)
├── build.gradle
├── settings.gradle
└── README.md
```

---

## 6. Hướng dẫn chạy dự án & Quy ước nhánh Git

### Chạy dự án trên Android Studio
1. Clone dự án về máy (ưu tiên đặt trong đường dẫn thư mục không dấu; nếu đường dẫn có dấu tiếng Việt trên Windows, thêm `android.overridePathCheck=true` vào `gradle.properties`):
   ```bash
   git clone https://github.com/t1endatj/grocer-go.git
   cd grocer-go
   git checkout develop
   ```
2. Mở thư mục dự án bằng **Android Studio**, chờ đồng bộ Gradle hoàn tất.
3. Chạy ứng dụng trên máy ảo hoặc thiết bị Android (`API 24+`).

### Cấu hình URL Backend theo build type (`API_BASE_URL`)
- **`debug` (mặc định):** Trỏ tới backend test cục bộ `http://10.0.2.2:18088` (địa chỉ loopback host từ Android Emulator) và chỉ cho phép HTTP cleartext tới `10.0.2.2` / `127.0.0.1` / `localhost` thông qua `app/src/debug/res/xml/network_security_config.xml`.
- **`release`:** Trỏ tới server production `https://grocer.caohoangphuc.id.vn` và tắt hoàn toàn HTTP cleartext (`app/src/main/res/xml/network_security_config.xml`).
- **Đổi URL khi test trên thiết bị Android thật:**
  - Cách 1 (khuyên dùng, không cần mở cleartext LAN): chuyển tiếp cổng USB bằng `adb reverse tcp:18088 tcp:18088` và build với:
    ```bash
    ./gradlew :app:installDebug -PAPI_BASE_URL=http://127.0.0.1:18088
    ```
  - Cách 2 (dùng IP LAN của máy tính chạy backend): thêm `<domain includeSubdomains="false">192.168.x.x</domain>` vào `app/src/debug/res/xml/network_security_config.xml` rồi build với:
    ```bash
    ./gradlew :app:installDebug -PAPI_BASE_URL=http://192.168.x.x:18088
    ```

### Quy ước nhánh Git
- `main`: Nhánh ổn định phục vụ báo cáo và nộp sản phẩm hoàn chỉnh.
- `develop`: Nhánh tích hợp chung để các thành viên gộp code và kiểm thử liên thông các Use Case.
