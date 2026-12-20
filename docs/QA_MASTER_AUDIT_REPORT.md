# BÁO CÁO MASTER AUDIT & KIỂM THỬ TOÀN DIỆN — GROCERGO

**Ngày thực hiện:** 2026-12-19  
**Nhánh làm việc:** `fix/qa-round5-and-issues-82-85`  
**Commit tham chiếu ban đầu:** `32c0852` (tiếp nối sau `be13bab` / `7463b7e`)  
**Commit hoàn thiện F1–F5:** `dab4d50` (F1), `fe423d4` (F2), `41b02fd` (F3), `b53e26c` (F4), `11b9f94` (F5)

---

## 1. Tổng quan thực hiện
- **Các giai đoạn đã hoàn thành:**
  - **Giai đoạn 1 (F1–F5):** Hoàn thiện toàn bộ 5 mục lệch spec, viết unit test chứng minh, cập nhật test cũ bị ảnh hưởng bởi khung giờ mới (`08:30 – 10:00`), commit riêng từng mục. *(Mục tùy chọn F6: `CartScreen.java:237` đã có sẵn link `"Nạp tiền"` ngay cạnh số dư ví khi checkout).*
  - **Giai đoạn 2 (Audit UC01–UC17):** Đối chiếu toàn bộ mã nguồn Android (`DemoStore`, `DemoOrders`, `DemoWallet`, `MarketData`, UI Screens), Backend (`Server.java`) và Schema PostgreSQL thật (`\d+`).
  - **Giai đoạn 3 (Kiểm thử E2E & Regression):** Chạy thành công **85/85** Android JUnit tests (16 suites), **11/11** Backend Maven tests, **14/14** PostgreSQL Integration tests (bao gồm 3 bài test Barrier(2) đồng thời), **1/1** UTF-8 Prepare test, và Live API Audit (`qa_round4_api.py`).
  - **Giai đoạn 4 (Tài liệu & Sơ đồ):** Xuất 6 bộ sơ đồ Mermaid (`docs/diagrams/*.md`) và ảnh PNG (`docs/diagrams/img/*.png`) bằng `mmdc`, cập nhật `README.md`.
- **Mục chưa kiểm chứng được trực tiếp (UNVERIFIED):**
  - Thao tác UI thủ công trên Android Emulator (polling 4s trực quan trên màn hình, chụp ảnh màn hình UI emulator) do chạy trong môi trường CLI headless. Logic polling và state sync đã được kiểm chứng ở tầng API/Unit Test.

---

## 2. Kết quả Giai đoạn 1 (F1–F5)

| Mục | Trước khi sửa | Sau khi sửa | Test chứng minh | Commit |
| :--- | :--- | :--- | :--- | :--- |
| **F1** | `DemoStore.eligible()` & `deliveryAreas()` giới hạn đồ khô theo `area.dryRadius`; chưa có siêu thị mẫu | Đồ khô bỏ điều kiện bán kính (`dryRadius`), chọn cửa hàng còn hàng gần nhất, phí ship tính theo km thực tế; thêm `S09` (`Bách Hóa Xanh Thảo Điền`); `hasDeliveryCoverage()` chỉ false khi không có sạp tươi/khô nào | `DeliveryCoverageTest.f1_dryGoodsIgnoreRadiusWhileFreshKeepsRadiusAndSelectsNearestDryShop`, `outsideAllOpenAreasHasNoProductsOrSlots` | `dab4d50` |
| **F2** | `DriverScreens.showProfile()` chưa hiển thị điểm sao và số lượt đánh giá tài xế | Dùng `orders.driverRating()` & `orders.driverReviewCount()`, hiển thị `"Chưa có đánh giá"` khi 0 lượt hoặc `"★ X.X / 5 · N lượt"` | `SpecConformanceF1ToF4Test.f2_driverProfileShowsNoReviewsThenSingleAndMultipleRatings` | `fe423d4` |
| **F3** | `AdminStore.areas` mặc định `08:30–09:30` và `10:30–11:45` | Khung tươi mặc định `08:30–10:00` (chốt `07:30`) và `10:30–12:00` (chốt `08:30`); 6 khung khô cố định giữ nguyên; cập nhật test cũ dùng `08:30 – 10:00` | `SpecConformanceF1ToF4Test.f3_defaultFreshSlotsAndDrySlotsBoundaries` | `41b02fd` |
| **F4** | `DemoStore.chooseOffer()` dùng chung trần `115%` cho cả phân đơn ban đầu và chuyển sạp | Phân đơn ban đầu khôi phục trần `120%` (`excluded.isEmpty()`); chuyển sạp giữ trần `115%` và `maxLineTotal` (`lineHoldLimit`) | `SpecConformanceF1ToF4Test.f4_initialDispatchAllows120PercentWhileReassignmentEnforces115Percent` | `b53e26c` |
| **F5** | `README.md` chưa có mục tổng hợp quy tắc nghiệp vụ & khác biệt | Bổ sung mục `3.7. Quy tắc nghiệp vụ và khác biệt so với tài liệu mô tả` (tạm giữ `ceil`, làm tròn, hoa hồng `5%`, 3 gian hàng, `COLLECTING`, `PLACED` 15s, polling 4s) | Đối chiếu trực tiếp `MarketData`, `DemoStore`, `Server.java` | `11b9f94` |

---

## 3. Kết quả Audit UC01–UC17

**Tổng quan:** 17/17 UC được kiểm tra: **16 PASS**, **1 PARTIAL** (`UC05` chưa kiểm chứng UI polling trực quan trên Emulator, nhưng API `/v1/state` & `Group3RealtimeTest` PASS).

| UC | Chức năng | Kết quả | Ghi chú / File liên quan |
| :-: | :--- | :---: | :--- |
| `UC01` | Đăng ký / đăng nhập & phân quyền | **PASS** | `AuthScreens.java`, `RegistrationScreen.java`, `Server.java` (`ServerAuthMatrixTest` 8/8, `integration.py` `test_01..04`) |
| `UC02` | Duyệt sản phẩm & giỏ hàng | **PASS** | `ShopScreen.java`, `CartScreen.java`, `DemoStore.java` (`DeliveryCoverageTest`) |
| `UC03` | Đặt đơn (OSM, khung giờ, luật hết hàng, tạm giữ 115%) | **PASS** | `CartScreen.java`, `OsmMapPicker.java`, `DemoStore.java`, `Server.java` (`Group1MoneyFixesTest`, `integration.py` `test_07, 11, 14`) |
| `UC04` | Nạp tiền vào ví | **PASS** | `AccountScreens.java`, `DemoWallet.java`, `Server.java` (`WalletComplaintServiceTest`) |
| `UC05` | Theo dõi đơn (polling 4s, ảnh cân, biên nhận) | **PARTIAL** | Logic đồng bộ & ACL ảnh `/v1/media` PASS (`Group3RealtimeTest`, `qa_round4_api.py` 24/24); **UNVERIFIED** trực quan trên Emulator |
| `UC06` | Đánh giá đơn hàng (gian hàng & tài xế) | **PASS** | `OrderScreens.java`, `DemoOrders.java`, `DriverScreens.java` (`SpecConformanceF1ToF4Test`, `Group2LogicAuthFixesTest`) |
| `UC07` | Gửi khiếu nại (trong 2h, ảnh + lý do) | **PASS** | `OrderScreens.java`, `WalletComplaintService.java`, `Server.java` (`qa_round4_api.py`) |
| `UC08` | Quản lý sản phẩm gian hàng | **PASS** | `SellerScreens.java`, `DemoStore.java`, `Server.java` (`InventoryProfileTest`) |
| `UC09` | Xử lý đơn con (cân ±10%, ảnh cân, giá <= hold, chuyển sạp) | **PASS** | `SellerScreens.java`, `SubOrderService.java`, `DemoStore.java`, `Server.java` (`qa_round4_api.py`, `Group1MoneyFixesTest`) |
| `UC10` | Xem và nhận chuyến (chống 2 tài xế nhận trùng) | **PASS** | `DriverScreens.java`, `Server.java` (`integration.py` `test_12` Barrier(2) x 3) |
| `UC11` | Thực hiện chuyến giao & ảnh bàn giao | **PASS** | `DriverScreens.java`, `Server.java` (`integration.py` `test_10`) |
| `UC12` | Duyệt gian hàng và tài xế | **PASS** | `AdminScreens.java`, `AdminStore.java`, `Server.java` (`Issues82To85AndRound5Test`) |
| `UC13` | Cấu hình hệ thống | **PASS** | `AdminScreens.java`, `AdminStore.java`, `Server.java` (`integration.py` `test_08`) |
| `UC14` | Duyệt khiếu nại & hoàn tiền 100% | **PASS** | `AdminScreens.java`, `DemoOrders.java`, `Server.java` (`integration.py` `test_13` Barrier(2) x 3) |
| `UC15` | Phân đơn tự động & gom chuyến (tối đa 3 sạp) | **PASS** | `DemoStore.java`, `OrderDispatchService.java`, `SpecConformanceF1ToF4Test` |
| `UC16` | Tính phí ship (`Haversine × 1,3`, thứ tự tuyến) | **PASS** | `ShippingCalculator.java`, `MarketData.java`, `DeliveryCoverageTest` |
| `UC17` | Quyết toán & hoàn tiền thừa (hoa hồng half-up) | **PASS** | `SettlementService.java`, `Money.java`, `DemoOrders.java`, `Server.java` (`Group1MoneyFixesTest`, `integration.py` `test_10`) |

---

## 4. Kết quả Kiểm thử E2E & Đồng thời
- **E2E Multi-shop Fulfillment (`integration.py` `test_10`):** Khách đặt đơn đa sạp → phân đơn & tạo chuyến → 2 tài xế cạnh tranh nhận chuyến (chỉ 1 thành công) → lấy hàng & bàn giao → quyết toán hoàn tiền thừa chính xác, cộng tiền sạp trừ hoa hồng đúng.
- **Out-of-stock & Reassignment (`Group1MoneyFixesTest`, `SpecConformanceF1ToF4Test`, `qa_round4_api.py`):** Báo hết hàng tại `PREPARING` → chuyển sạp tối đa 1 lần trong ngưỡng `115%` hold; nếu toàn bộ món hủy → đơn `CANCELLED`, hoàn 100% tạm giữ.
- **Concurrency & Idempotency (`integration.py` `test_05, 12, 13, 14` & `ServerConcurrencyTest` 3/3):**
  - 2 tài xế cùng `claimTrip` (Barrier x3): luôn `[200, 409]`.
  - 2 Admin cùng `resolveComplaint` (Barrier x3): hoàn tiền đúng 1 lần duy nhất.
  - Khách gửi 2 `placeOrder` đồng thời (Barrier x3): số dư không âm, không giữ tiền sai.

---

## 5. Danh sách lỗi / SPEC GAP / UNVERIFIED
- **Critical / High:** Không còn lỗi Critical/High mở nào trong tầng Domain & Backend API sau khi hoàn tất F1–F5 và bản sửa `32c0852`.
- **Medium (Lưu ý vận hành):** `qa_round4_api.py` ghi nhận `/v1/auth` với `DEMO_OTP_ENABLED=true` (trên stack test cô lập) chấp nhận `123456`; khi triển khai production bắt buộc giữ `DEMO_OTP_ENABLED=false` (mặc định trong `backend/compose.yml`).
- **UNVERIFIED:** Kiểm thử trực quan polling 4 giây và chụp ảnh màn hình UI trên Android Emulator (cần thao tác GUI thủ công).

---

## 6. Kết quả Regression Test

| Test Suite | Tổng | PASS | FAIL | SKIPPED | Thời gian | Lệnh thực thi | File Log |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- | :--- |
| Android JUnit (`app`) | 85 | 85 | 0 | 0 | ~2s (cached) | `./gradlew :app:testDebugUnitTest` | `docs/qa-evidence/gradle-master-audit.log` |
| Backend Maven (`ServerAuthMatrixTest` + `ServerConcurrencyTest`) | 11 | 11 | 0 | 0 | ~2.5s | `python3 backend/build.py build --stage test` | `docs/qa-evidence/backend-build-master-audit.log` |
| PostgreSQL Integration (`integration.py`) | 14 | 14 | 0 | 0 | 125.843s | `python3 backend/tests/integration.py -v` | `docs/qa-evidence/integration-master-audit.log` |
| UTF-8 Prepare (`test_prepare_utf8.py`) | 1 | 1 | 0 | 0 | 0.061s | `python3 backend/tests/test_prepare_utf8.py` | `docs/qa-evidence/prepare-utf8-master-audit.log` |
| Live API Audit (`qa_round4_api.py`) | Full | Full | 0 | 0 | ~41s | `python3 backend/tests/qa_round4_api.py` | `docs/qa-evidence/qa-round4-api-master-audit.log` |

---

## 7. Tài liệu & Sơ đồ

| Sơ đồ | Nguồn trong code / Database | Tệp Mermaid | Ảnh PNG |
| :--- | :--- | :--- | :--- |
| ERD PostgreSQL 16 | `backend/migrations/001_initial.sql`, `\d+` (`pg-tables-detail.txt`) | `docs/diagrams/erd.md` | `docs/diagrams/img/erd-1.png` |
| Trạng thái đơn hàng | `MarketData.Stage`, `Order.stage()`, `Server.java` | `docs/diagrams/order-state.md` | `docs/diagrams/img/order-state-1.png` |
| Luồng nghiệp vụ chính | `DemoStore`, `DemoOrders`, `SellerScreens`, `DriverScreens`, `AdminScreens` | `docs/diagrams/business-flow.md` | `docs/diagrams/img/business-flow-1.png` |
| Sequence Diagrams (4.1–4.3) | `Server.java`, `SettlementService`, `WalletComplaintService` | `docs/diagrams/sequences.md` | `docs/diagrams/img/sequences-3.png` |
| Use Case Diagram | `UC01–UC17`, 4 Role Screens + Hệ thống | `docs/diagrams/use-cases.md` | `docs/diagrams/img/use-cases-1.png` |
| Kiến trúc hệ thống | `app/build.gradle`, `RemoteActions.java`, `Server.java`, `compose.yml` | `docs/diagrams/architecture.md` | `docs/diagrams/img/architecture-1.png` |

---

## 8. Git và Commit
- **Nhánh:** `fix/qa-round5-and-issues-82-85`
- **Các commit đã tạo:**
  - `dab4d50` — `fix(F1): remove dry goods radius restriction and add supermarket sample`
  - `fe423d4` — `fix(F2): display driver rating and review count in driver profile`
  - `41b02fd` — `fix(F3): align default fresh delivery time slots with spec`
  - `b53e26c` — `fix(F4): restore 120% cap for initial dispatch while keeping 115% on reassignment`
  - `11b9f94` — `docs(F5): document business rules and spec differences in README`
  - Commit tài liệu, sơ đồ & báo cáo QA sẽ được tạo ngay sau khi lưu báo cáo này.

---

## 9. Kết luận
Hệ thống **GrocerGo** trên nhánh `fix/qa-round5-and-issues-82-85` đã hoàn thiện các điểm lệch spec **F1–F5**, vượt qua toàn bộ **85/85 Android Unit Tests**, **11/11 Backend Maven Tests**, và **14/14 PostgreSQL Integration Tests** (bao gồm kiểm thử đồng thời). Các luồng nghiệp vụ xuyên suốt từ Khách hàng → Hệ thống phân đơn → Người bán → Tài xế → Quyết toán/Hoàn tiền → Đánh giá/Khiếu nại/Admin đều liên thông nhất quán. Phần duy nhất chưa kiểm chứng là thao tác UI trực quan trên Android Emulator.
