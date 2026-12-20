# Sơ đồ Luồng Nghiệp vụ Chính (GrocerGo Business Flow)

> **Nguồn đối chiếu:** `CartScreen.java`, `DemoStore.java`, `DemoOrders.java`, `SellerScreens.java`, `DriverScreens.java`, `AdminScreens.java`, `Server.java`.

```mermaid
flowchart TD
    A["Khách hàng: Chọn địa chỉ OSM, thêm giỏ, chọn khung giờ & luật hết hàng"] --> B{"Ví >= Tạm giữ?\nceil(115%*(hàng+sơ chế)) + 100% ship"}
    B -- "Không đủ" --> B1["Yêu cầu nạp thêm tiền vào ví (UC04)"]
    B1 --> A
    B -- "Đủ số dư" --> C["Đặt đơn (PLACED): Khóa tiền tạm giữ, giữ snapshot FeePolicy"]

    C --> D{"Khách hủy trong 15s\n(trước dispatch)?"}
    D -- "Có" --> Z1["Đơn CANCELLED & Hoàn 100% tạm giữ"]
    D -- "Không (sau 15s)" --> E["Phân đơn tự động (UC15):\nTươi <= R & 120% & >=4.0★ & gần nhất;\nKhô bỏ bán kính; Tối đa 3 gian hàng"]

    E --> F["Tạo đơn con (Stop) theo từng gian hàng (PREPARING)"]
    F --> G["Người bán xử lý đơn con (UC09)"]

    G --> G1{"Còn hàng?"}
    G1 -- "Hết hàng" --> G2{"Luật hết hàng của khách"}
    G2 -- "Hủy món" --> G3["Hủy dòng & hoàn phần tạm giữ của dòng"]
    G2 -- "Chuyển sạp (tối đa 1 lần)" --> G4{"Tìm sạp thay thế <= 115% hold\n& trong tối đa 3 sạp?"}
    G4 -- "Có" --> F
    G4 -- "Không" --> G3
    G3 --> G5{"Còn món hiệu lực?"}
    G5 -- "Không" --> Z1
    G5 -- "Có" --> H

    G1 -- "Còn hàng" --> G6["Cân thực tế (±10%), nhập giá (<= hold), chụp ảnh cân & bấm Sẵn sàng"]
    G6 --> H{"Tất cả Stop còn hiệu lực\nđã READY?"}
    H -- "Chưa" --> G
    H -- "Rồi" --> I["Tạo chuyến giao (WAITING_DRIVER)"]

    I --> J["Tài xế đã duyệt nhận chuyến (UC10 -> COLLECTING)"]
    J --> K["Lấy hàng lần lượt theo tuyến gần khách nhất -> gần điểm trước (UC11)"]
    K --> L["Đến nhà khách, chụp ảnh bàn giao & bấm Đã giao (DELIVERED)"]

    L --> M["Quyết toán tự động (UC17):\nHoàn tiền thừa cho khách;\nCộng tiền sạp = thực thu - hoa hồng"]
    M --> N["Khách đánh giá 1-5★ gian hàng & tài xế (UC06)"]
    M --> O{"Khách khiếu nại trong 2h\nkèm ảnh + lý do? (UC07)"}
    O -- "Có" --> P["Admin xét duyệt (UC14):\nDuyệt -> Hoàn 100% món lỗi & trừ ví sạp"]
```
