# Sequence Diagrams — Các luồng giao dịch trọng yếu

> **Nguồn đối chiếu:** `Server.java`, `DemoStore.java`, `DemoOrders.java`, `DemoWallet.java`, `SettlementService.java`, `WalletComplaintService.java`.

## 4.1. Đặt đơn và tạm giữ tiền (UC03, UC15, UC16)

```mermaid
sequenceDiagram
    actor Customer as Khách hàng
    participant App as Android App (CartScreen/DemoStore)
    participant API as REST API (Server.java)
    participant DB as PostgreSQL (order_records/domain_state)

    Customer->>App: Chọn địa chỉ, khung giờ, bấm Đặt đơn
    App->>App: Tính phí ship (Haversine x 1.3), tạm giữ 115% + 100% ship
    App->>API: POST /v1/commands {op: "placeOrder", requestId}
    API->>DB: BEGIN TRANSACTION + SELECT domain_state FOR UPDATE
    API->>API: Kiểm tra idempotency (command_receipts)
    API->>API: Kiểm tra khung giờ & số dư ví (walletBalance >= hold)
    alt Ví không đủ tiền
        API-->>App: 409 Conflict (Số dư ví không đủ)
        App-->>Customer: Thông báo thiếu tiền + link Nạp tiền
    else Đủ tiền & hợp lệ
        API->>API: planOrder() - Phân đơn tối đa 3 sạp (tươi <= R & 120%, khô bỏ R)
        API->>DB: INSERT order_records (stage = PLACED, snapshot FeePolicy & hold)
        API->>DB: INSERT command_receipts & audit_events
        API->>DB: COMMIT
        API-->>App: 200 OK (snapshot đơn mới & số dư sau tạm giữ)
        App-->>Customer: Hiển thị đơn Đã đặt (có thể hủy trong 15s trước dispatch)
    end
```

## 4.2. Quyết toán và hoàn tiền thừa (UC11, UC17)

```mermaid
sequenceDiagram
    actor Driver as Tài xế
    participant App as Android App (DriverScreens)
    participant API as REST API (Server.java)
    participant DB as PostgreSQL

    Driver->>App: Chụp ảnh bàn giao (/v1/media HANDOVER) & bấm Đã giao
    App->>API: POST /v1/commands {op: "finishTrip", orderNumber, requestId}
    API->>DB: BEGIN TRANSACTION + SELECT order_records FOR UPDATE
    API->>API: Kiểm tra quyền tài xế sở hữu chuyến & đã có ảnh bàn giao
    API->>API: Kiểm tra trạng thái == DELIVERING (chống quyết toán trùng)
    API->>API: Tính tổng thực thu = sum(actualPrices), hoa hồng (half-up) theo FeePolicy snapshot
    API->>API: Tiền thừa hoàn khách = max(0, activeHold - actualTotal)
    API->>API: Cộng doanh thu từng sạp = goods - commission
    API->>DB: UPDATE order_records (delivered = true, stage = DELIVERED, paidShops)
    API->>DB: INSERT command_receipts & audit_events
    API->>DB: COMMIT
    API-->>App: 200 OK (Đơn hoàn tất & số liệu quyết toán)
```

## 4.3. Khiếu nại và hoàn tiền (UC07, UC14)

```mermaid
sequenceDiagram
    actor Customer as Khách hàng
    actor Admin as Quản trị viên
    participant API as REST API (Server.java)
    participant DB as PostgreSQL

    Customer->>API: POST /v1/media (category = COMPLAINT, ảnh JPEG/PNG)
    API->>DB: INSERT media (owner_phone, content)
    API-->>Customer: 200 OK (mediaId)

    Customer->>API: POST /v1/commands {op: "submitComplaint", orderNumber, line, reason, mediaId}
    API->>DB: BEGIN + SELECT order_records FOR UPDATE
    API->>API: Kiểm tra chủ đơn, đã DELIVERED, còn trong 2 giờ (now - deliveredAt <= 2h)
    API->>DB: UPDATE order_records (complaintStatus = PENDING) & COMMIT
    API-->>Customer: 200 OK

    Admin->>API: POST /v1/commands {op: "resolveComplaint", orderNumber, approve: true, requestId}
    API->>DB: BEGIN + SELECT order_records FOR UPDATE
    API->>API: Kiểm tra role == ADMIN & complaintStatus == PENDING (chống hoàn trùng)
    API->>API: Tính refundAmount = 100% giá trị món lỗi, trừ số dư gian hàng lỗi
    API->>DB: UPDATE order_records (complaintStatus = APPROVED, refundSettled = true) & COMMIT
    API-->>Admin: 200 OK (Đã duyệt hoàn tiền)
```
