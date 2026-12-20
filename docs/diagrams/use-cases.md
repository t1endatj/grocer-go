# Use Case Diagram — Hệ thống Đi chợ Hộ (GrocerGo UC01–UC17)

> **Nguồn đối chiếu:** `README.md`, `MainActivity.java`, `AuthScreens.java`, `ShopScreen.java`, `CartScreen.java`, `OrderScreens.java`, `AccountScreens.java`, `SellerScreens.java`, `DriverScreens.java`, `AdminScreens.java`, `Server.java`.

```mermaid
flowchart LR
    Customer(["Khách hàng"])
    Seller(["Người bán"])
    Driver(["Tài xế"])
    Admin(["Quản trị viên"])
    System(["Hệ thống GrocerGo"])

    subgraph GrocerGo ["Hệ thống Đi chợ Hộ (UC01 – UC17)"]
        UC01["UC01: Đăng ký / Đăng nhập"]
        UC02["UC02: Duyệt sản phẩm & Giỏ hàng"]
        UC03["UC03: Đặt đơn (OSM, Khung giờ, Tạm giữ)"]
        UC04["UC04: Nạp tiền vào ví"]
        UC05["UC05: Theo dõi đơn & Biên nhận"]
        UC06["UC06: Đánh giá đơn hàng"]
        UC07["UC07: Gửi khiếu nại (trong 2h)"]

        UC08["UC08: Quản lý sản phẩm"]
        UC09["UC09: Xử lý đơn con (Cân, Giá, Ảnh cân)"]

        UC10["UC10: Xem & Nhận chuyến"]
        UC11["UC11: Thực hiện chuyến giao & Ảnh bàn giao"]

        UC12["UC12: Duyệt gian hàng & tài xế"]
        UC13["UC13: Cấu hình hệ thống"]
        UC14["UC14: Duyệt khiếu nại & Hoàn tiền"]

        UC15["UC15: Phân đơn tự động & Gom chuyến"]
        UC16["UC16: Tính phí ship (Haversine x 1.3)"]
        UC17["UC17: Quyết toán & Hoàn tiền thừa"]
    end

    Customer --> UC01
    Customer --> UC02
    Customer --> UC03
    Customer --> UC04
    Customer --> UC05
    Customer --> UC06
    Customer --> UC07

    Seller --> UC01
    Seller --> UC08
    Seller --> UC09

    Driver --> UC01
    Driver --> UC10
    Driver --> UC11

    Admin --> UC01
    Admin --> UC12
    Admin --> UC13
    Admin --> UC14

    System --> UC15
    System --> UC16
    System --> UC17

    UC03 -.->|include| UC16
    UC03 -.->|include| UC15
    UC11 -.->|include| UC17
```
