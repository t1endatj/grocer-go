# Sơ đồ Trạng thái Đơn hàng (Order State Diagram)

> **Nguồn đối chiếu:** `MarketData.Stage`, `MarketData.Order.stage()`, `DemoStore`, `DemoOrders`, `Server.java`.

```mermaid
stateDiagram-v2
    [*] --> PLACED : Khách đặt đơn (tạm giữ 115% + 100% ship)

    PLACED --> CANCELLED : Khách hủy (cancelOrder) hoặc Admin hủy (cancelOverdue)\n[Hoàn 100% tạm giữ]
    PLACED --> DISPATCHING : Sau 15 giây (dispatchStarted = true)

    DISPATCHING --> PREPARING : Có ít nhất 1 đơn con (Stop) được gán sạp
    DISPATCHING --> CANCELLED : Không có sạp phù hợp / toàn bộ dòng bị hủy\n[Hoàn 100% tạm giữ]

    PREPARING --> WAITING_DRIVER : Tất cả Stop còn hiệu lực đều ở trạng thái READY\n(Seller cân ±10%, ảnh cân, giá <= hold)
    PREPARING --> CANCELLED : Tất cả món báo hết hàng không chuyển được sạp\n[Hoàn 100% tạm giữ]
    PREPARING --> CANCELLED : Admin hủy quá hạn (cancelOverdue)\n[Hoàn 100% tạm giữ]

    WAITING_DRIVER --> COLLECTING : Tài xế đã duyệt nhận chuyến (claimTrip)\n[Khách thấy "Đang giao", Tài xế/Admin thấy "Gom món"]
    WAITING_DRIVER --> CANCELLED : Admin hủy quá hạn (cancelOverdue)\n[Hoàn 100% tạm giữ]

    COLLECTING --> DELIVERING : Tài xế lấy xong tất cả Stop (pickupStop -> nextPickup == -1)

    DELIVERING --> DELIVERED : Tài xế chụp ảnh bàn giao & hoàn tất (finishTrip)\n[Quyết toán: hoàn tiền thừa cho khách, cộng tiền sạp trừ hoa hồng]

    DELIVERED --> [*]
    CANCELLED --> [*]
```

## Bảng ánh xạ trạng thái & tác nhân

| Trạng thái (`Stage`) | Nhãn chuẩn | Hiển thị Khách hàng | Tác nhân kích hoạt | Hoàn tiền |
| :--- | :--- | :--- | :--- | :--- |
| `PLACED` | Đã đặt | Đã đặt | Khách hàng (`placeOrder`) | — |
| `DISPATCHING` | Đang phân đơn | Đang phân đơn | Hệ thống (sau 15s) | — |
| `PREPARING` | Đang chuẩn bị | Đang chuẩn bị | Hệ thống / Người bán (`acceptStop`, `prepareStop`, `reportOutOfStock`) | Hoàn hold dòng nếu món bị hủy |
| `WAITING_DRIVER` | Chờ tài xế | Chờ tài xế | Hệ thống (khi `allReady() == true`) | — |
| `COLLECTING` | Gom món | Đang giao (`trackingStep = 4`) | Tài xế (`claimTrip`, `pickupStop`) | — |
| `DELIVERING` | Đang giao | Đang giao | Tài xế (`pickupStop` điểm cuối) | — |
| `DELIVERED` | Hoàn tất | Hoàn tất | Tài xế (`finishTrip`) | Hoàn tiền thừa (`hold - actual`) |
| `CANCELLED` | Đã hủy | Đã hủy | Khách (khi `PLACED`), Hệ thống (hết hàng), Admin (`cancelOverdue`) | Hoàn 100% tiền tạm giữ |
