# BÁO CÁO KIỂM THỬ QA ĐỘC LẬP — VÒNG 5 (REGRESSION)
**Dự án:** GrocerGo ("Đi chợ HỘ")  
**Thời gian thực hiện:** 2026-12-19 18:25–18:35 (+07:00)  
**Nhánh kiểm thử:** `develop` tại commit `7463b7e` (`Merge pull request #81 from t1endatj/fix/linh-qa-business-logic`, bao gồm toàn bộ commit của `origin/fix/linh-qa-business-logic` tại `002d4c3` + UI fixes PR #80).  
**Trạng thái working tree trước QA:** Sạch (`nothing to commit, working tree clean`), không sửa bất kỳ file production nào.

---

## 0. XÁC NHẬN MÔI TRƯỜNG & BẰNG CHỨNG CHẠY THỰC TẾ
1. **Gradle Android (`:app:testDebugUnitTest :app:assembleDebug :app:assembleRelease`):**
   - **Kết quả:** `BUILD SUCCESSFUL in 44s` (Log: `docs/qa-evidence/gradle-round5.log`).
   - **Unit test JUnit:** **78/78 Đạt** (0 fail, 0 error, 0 skip) trên 14 test suites (`BusinessLogicQaRegressionTest`, `Group1MoneyFixesTest`, `Group2LogicAuthFixesTest`, `Group3RealtimeTest`, `Round4IndependentQaTest`, `InventoryProfileTest`, `OperationalAlertsTest`, `ReferenceCatalogTest`, `SettlementLedgerTest`, `DeliveryCoverageTest`, `OrderPhotosJsonTest`, `ImageUploadServiceTest`, `CloudinaryImageStorageProviderTest`, `WalletComplaintServiceTest`).
   - **BuildConfig đã kiểm tra:**
     - `debug`: `API_BASE_URL = "http://10.0.2.2:18088"`, `DEBUG = true`
     - `release`: `API_BASE_URL = "https://grocer.caohoangphuc.id.vn"`, `DEBUG = false`
2. **Backend Build (`python3 backend/build.py build --stage test`):**
   - **Kết quả:** **Không đạt** khi chạy Maven test compile (`backend/pom.xml` thiếu dependency `junit`, dẫn đến `package org.junit does not exist` ở `ServerAuthMatrixTest.java` và `ServerConcurrencyTest.java`; log: `docs/qa-evidence/backend-build-round5.log`).
   - **Workaround để dựng server test:** Chạy `python3 backend/prepare.py generate` + `mvn -q -f backend/pom.xml -Dmaven.test.skip=true package`, stage vào `backend/runtime/test.jar` và chạy Docker PostgreSQL 16 + API cô lập trên `127.0.0.1:18088` (`GET /health` -> `{"database":"postgresql","smsMode":"demo","status":"ok"}`).
3. **Integration Test (`python3 backend/tests/integration.py`):**
   - **Kết quả:** **14/14 Đạt** trong `125.848s` trên PostgreSQL thật (Log: `docs/qa-evidence/integration-round5.log`).
   - Bao gồm `test_12` (2 tài xế `claimTrip` x 3 lượt Barrier(2)), `test_13` (2 Admin `resolveComplaint` x 3 lượt Barrier(2), hoàn đúng 1 lần `466.100 + 18.900 = 485.000`), `test_14` (1 khách 2 `placeOrder` đồng thời x 3 lượt Barrier(2), số dư không âm).
4. **Live API Audit (`python3 backend/tests/qa_round4_api.py`):**
   - **Kết quả:** Script chạy hoàn tất (exit code 0), ghi nhận chi tiết các lỗi đã sửa và chưa sửa (Log: `docs/qa-evidence/qa-round4-api-round5.log` & `docs/qa-evidence/round4-live-api-audit.log`).
5. **UTF-8 Prepare Test (`python3 backend/tests/test_prepare_utf8.py`):**
   - **Kết quả:** **1/1 Đạt** (`0.050s`, không cần `PYTHONUTF8=1`; log: `docs/qa-evidence/prepare-utf8-round5.log`).

---

## 1. BẢNG KẾT QUẢ CHI TIẾT CÁC CA KIỂM THỬ TRỌNG TÂM (PHẦN A–D)

| Mã TC | Mục tiêu | Dữ liệu đầu vào | Kết quả mong đợi | Kết quả thực tế | Đạt / Không đạt | Bằng chứng |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R3-BUG-01** | Chặn client giả mạo trường nhạy cảm trong batch | `walletBalance`, `deliveryFee`, `commissionPercent`, `totalAmount` ở top-level, batch item cấp 1, nested cấp 2 | Tất cả bị từ chối `400`, batch hợp lệ `200`, ví giữ nguyên `500.000` | Top-level `400`; **batch item cấp 1 `200`**, **nested cấp 2 `200`** (vẫn lọt kiểm tra) | **Không đạt** | `qa-round4-api-round5.log` |
| **R3-BUG-02** | Cô lập dữ liệu chéo sạp trong `snapshot()` | Đơn 2 sạp (`S01`, `S02`), có `SECRET_NOTE_SHOP_A`, cân/giá/ảnh cân S01 | `S02` không thấy `customerPhone`, địa chỉ giao, `actualPrices[0]`, `weights[0]`, `scalePhotos[0]`, ghi chú S01; `d2` không thấy chuyến | `S02` vẫn nhận `customerPhone`, `address`, `actualPrices=[18900,0]`, `weights=[525,0]`, `scalePhotos[0]`, `SECRET_NOTE_SHOP_A=True`. Tài xế `d2` bị chặn (`d2Sees=False`) | **Không đạt** (Rò rỉ S01->S02) | `qa-round4-api-round5.log` |
| **R3-BUG-03** | Seller không thấy & không hủy được đơn `PLACED` | Đơn `#1014` ở trạng thái `PLACED` (`dispatchStarted=False`), S01 gọi `reportOutOfStock` | S01 không thấy đơn (`False`); `reportOutOfStock` trả `409`/`404` | `sellerSeesPlacedOrder=True`; `reportOutOfStock` trả **`200`**, `cancelledLines=[True]` | **Không đạt** | `qa-round4-api-round5.log` |
| **R3-BUG-04** | Chặn `cancelOrder` & `reportOutOfStock` sai trạng thái | `cancelOrder` tại `DISPATCHING/PREPARING/READY`; `reportOutOfStock` tại `READY` | Tất cả trả `409`, JSON đơn không đổi | `cancelOrder` trả `409` (Đạt); **`reportOutOfStock` trên `READY` trả `200`** | **Không đạt** (Sửa chưa hết) | `qa-round4-api-round5.log` |
| **R3-BUG-05** | Chuyển sạp dùng trần hold dòng `115%` thay vì `120%` | 500g @ 100.000/kg (hold `57.500`): sạp `100%` (`50.000`), `120%` (`60.000`), `121%` | `100%` nhận; `120%` & `121%` bị loại; README giải thích rõ 115% vs 120% | `DemoStore.java:438` vẫn dùng trần `120%` (`todayPrice * 100 > unitPrice * 120`) cho chuyển sạp | **Không đạt** | `DemoStore.java#L437-438` |
| **R3-BUG-06** | `holdAmount` lưu cố định theo đơn | Đơn mới `100.000 + 15.000 = 130.000`; đơn cũ `132.250` | Giá trị hold giữ nguyên khi nạp lại | Đã cố định ở `Group1MoneyFixesTest` & `Round4IndependentQaTest` | **Đạt** | `gradle-round5.log` |
| **R3-BUG-07** | Hold tính theo từng dòng (`ceil(115%)`) | 2 dòng `1.001đ` -> mỗi dòng `1.152đ`, `holdGoods=2.304đ`; bộ chuẩn `130k/156k/482k/97k` | Khớp từng đồng khi đặt, hủy món, hoàn tiền | 6/6 test trong `Group1MoneyFixesTest` & `Round4IndependentQaTest` đạt | **Đạt** | `gradle-round5.log` |
| **R3-BUG-08** | OTP mẫu `"123456"` chỉ bật khi `DEMO_OTP_ENABLED` & debug | Gửi `/v1/auth` với `otp="123456"` không bật cờ; kiểm tra `DemoAccounts` | Bị từ chối khi cờ tắt và ở bản `release` | `Server.java:1109` & `DemoAccounts.java:14` chấp nhận `"123456"` vô điều kiện | **Không đạt** | `Server.java#L1109`, `qa-round4-api-round5.log` |
| **R4-NEW-01** | `attachPhotos(SCALE)` chỉ hợp lệ khi stop `ACCEPTED` | Gọi tại `PENDING`, `ACCEPTED`, `READY`, sau `DELIVERED` | `PENDING=409`, `ACCEPTED=200`, `READY=409`, `DELIVERED=409`, JSON không đổi khi 409 | Khớp 100% (`409 / 200 / 409 / 409`, `jsonIdentical=True`) | **Đạt** | `qa-round4-api-round5.log` |
| **R4-NEW-02** | Phân quyền `GET /v1/media/{id}` theo stop & vai | 24 ma trận truy cập ảnh cân (S01/S02/Khách/Khách khác/Admin), bàn giao, khiếu nại | Chỉ đúng chủ thể liên quan trả `200`, còn lại `403`/`404` | 24/24 ca khớp kỳ vọng (`403` cho truy cập chéo, `200` cho chủ sở hữu/đơn liên quan) | **Đạt** | `qa-round4-api-round5.log` |
| **R4-NEW-03** | `BuildConfig.API_BASE_URL` tách debug/release | Kiểm tra `BuildConfig.java` của `debug` & `release`; quét chuỗi hardcode | Debug -> `10.0.2.2:18088`, Release -> `https://grocer.caohoangphuc.id.vn`, 0 hardcode | Debug & Release đúng `BuildConfig`; `grep` `app/src/main` = `NONE` | **Đạt** | `BuildConfig.java`, `grep` |
| **R4-NEW-04** | `prepare.py generate` chạy không cần `PYTHONUTF8=1` | Chạy `test_prepare_utf8.py` | Pass không lỗi encoding | Pass (`1 test in 0.050s`) | **Đạt** | `prepare-utf8-round5.log` |
| **TC-28/29/30** | Đồng thời `claimTrip`, `resolveComplaint`, `placeOrder` x 3 lượt | `Barrier(2)` x 3 lượt trên PostgreSQL thật | Mỗi lượt `[200, 409]`, hoàn tiền đúng 1 lần, ví không âm | 3/3 ca x 3 lượt đạt (`integration.py` `test_12`, `test_13`, `test_14`) | **Đạt** | `integration-round5.log` |
| **TC-16 API** | 7 thao tác chéo sạp của Seller B lên stop 0 của Seller A | `acceptStop`, `fillSampleMeasurements`, `updateWeight`, `updateActualPrice`, `attachPhotos`, `reportOutOfStock`, `prepareStop` | Cả 7 trả `403` | Cả 7 trả `403` trên API thật và đạt ở `Group2LogicAuthFixesTest` | **Đạt** | `qa-round4-api-round5.log`, `gradle-round5.log` |
| **BUG-01..06,08** | Hồi quy nghiệp vụ (khung giờ, chuyển sạp, hủy dòng, cân ±10%, ship, hoa hồng, khiếu nại) | Bộ JUnit `BusinessLogicQaRegressionTest`, `Group1MoneyFixesTest`, `Group2LogicAuthFixesTest` | Pass toàn bộ | 24/24 test đạt | **Đạt** | `gradle-round5.log` |

---

## 2. TỔNG HỢP THEO MÃ LỖI

- **BUG-01 .. BUG-08:** **Đã sửa** (xác nhận qua `BusinessLogicQaRegressionTest`, `Group3RealtimeTest`, `integration.py` `test_12..14`). *(Lưu ý: `TC-31` UI polling 4 giây trên emulator chưa kiểm chứng).*
- **NEW-01 .. NEW-09:** **Đã sửa** (xác nhận qua `Group1MoneyFixesTest`, `Group2LogicAuthFixesTest`).
- **R3-BUG-01:** **Chưa sửa hết** (chặn top-level `400`, nhưng vẫn lọt ở batch item cấp 1 và nested cấp 2 -> `200`).
- **R3-BUG-02:** **Chưa sửa** (khách/tài xế cô lập tốt, nhưng Seller B vẫn nhận dữ liệu thô của Seller A trong `snapshot()`).
- **R3-BUG-03:** **Chưa sửa** (Seller vẫn thấy đơn `PLACED` và gọi `reportOutOfStock` trả `200`).
- **R3-BUG-04:** **Sửa chưa hết** (`cancelOrder` khi `DISPATCHING/PREPARING/READY` trả `409` đạt; nhưng `reportOutOfStock` trên `READY` vẫn trả `200`).
- **R3-BUG-05:** **Chưa sửa** (`DemoStore.java` vẫn áp trần `120%` khi chuyển sạp thay vì trần `115%` hold của dòng; `README.md` chưa có mục giải thích).
- **R3-BUG-06:** **Đã sửa**.
- **R3-BUG-07:** **Đã sửa**.
- **R3-BUG-08:** **Chưa sửa** (`Server.java` và `DemoAccounts.java` vẫn nhận OTP `"123456"` vô điều kiện, chưa có cờ `DEMO_OTP_ENABLED` và chưa chặn trên bản `release`).
- **R4-NEW-01:** **Đã sửa** (verified live API).
- **R4-NEW-02:** **Đã sửa** (verified live API 24/24 ca).
- **R4-NEW-03:** **Đã sửa** (verified `BuildConfig` debug/release & `grep`).
- **R4-NEW-04:** **Đã sửa** (verified `test_prepare_utf8.py`).

---

## 3. LỖI MỚI / LỖI HỆ THỐNG PHÁT HIỆN THÊM

1. **[MỚI - Mức Cao] `backend/build.py` / `backend/pom.xml` build thất bại khi biên dịch test:**
   - **Hiện tượng:** Chạy `python3 backend/build.py build --stage test` báo lỗi `package org.junit does not exist` tại `ServerAuthMatrixTest.java` và `ServerConcurrencyTest.java` vì `backend/pom.xml` không khai báo dependency JUnit.
   - **Nơi nên sửa:** `backend/pom.xml` (thêm `junit:junit` scope `test` hoặc tách profile build).
2. **[Mức Trung bình] `README.md` còn mô tả kiến trúc Firebase/Firestore cũ:**
   - **Hiện tượng:** Các dòng 98, 101, 133, 147 vẫn ghi `Firestore Transaction`, `Firebase Authentication`, `Cloud Firestore (SnapshotListener)`.
   - **Nơi nên sửa:** `README.md`.

---

## 4. MỤC "CHƯA KIỂM CHỨNG ĐƯỢC"

- **Phần B (TC-31, PC-05 trên Emulator):** Kiểm tra polling 4 giây trên 4 màn hình (`DRIVER`, `DRIVER_ROUTE`, `RECEIPT`, `ADMIN_COMPLAINTS`), thoát/vào lại 3 lần không nhân đôi thông báo, thao tác đồng thời 2 vai qua UI. **Lý do:** Chạy trong phiên CLI không có tương tác GUI/chụp màn hình thủ công trên emulator.
- **Phần E & Phần F (E1, E2, F1–F5 qua UI Emulator + ảnh chụp màn hình từng mốc):** Chưa thực hiện thao tác UI trực tiếp trên emulator và chụp ảnh màn hình từng bước. Logic nghiệp vụ tương ứng đã được kiểm chứng ở tầng unit test và API PostgreSQL.

---

## 5. SO SÁNH 5 VÒNG (DỰA TRÊN BẰNG CHỨNG ĐO ĐƯỢC)

| Vòng | Nhánh / Commit | Ghi chú kết quả |
| :--- | :--- | :--- |
| Vòng 1 | — | 37/48 |
| Vòng 2 | — | 23/42 |
| Vòng 3 | — | 34/42 |
| Vòng 4 | `a3c1962` | 37/42 (chưa có các sửa R3/R4) |
| **Vòng 5** | `develop` (`7463b7e`, gồm PR #81 `002d4c3`) | **Unit test:** 78/78 Đạt; **Integration PostgreSQL:** 14/14 Đạt; **R4-NEW-01..04:** 4/4 Đã sửa; **R3-BUG-01..08:** 2 Đã sửa (06, 07), 2 Sửa chưa hết (01, 04), 4 Chưa sửa (02, 03, 05, 08); **UI Emulator (Phần E/F/TC-31):** Chưa kiểm chứng. |

---

## 6. KẾT LUẬN GO / NO-GO & CÁC ĐIỂM NHÓM CẦN CHỐT

**Kết luận: NO-GO (Chưa đạt điều kiện phát hành/bảo vệ chính thức, cần xử lý nốt các lỗi R3 còn tồn đọng và chốt văn bản).**
- **Điểm tích cực:** Toàn bộ 4 lỗi **R4-NEW-01..04** đã được sửa triệt để; đồng thời trên PostgreSQL thật (`TC-28/29/30`) và 78 unit test đạt 100%; UI build cả `debug` và `release` thành công.
- **Điểm bắt buộc sửa trước khi bảo vệ:**
  1. `R3-BUG-01`: Lọc đệ quy các trường cấm trong `batch` item và nested object.
  2. `R3-BUG-02` & `R3-BUG-03` & `R3-BUG-04`: Ẩn dữ liệu sạp khác trong `snapshot()` cho Seller; ẩn đơn `PLACED` với Seller và chặn `reportOutOfStock` ở `PLACED` và `READY` (`409`).
  3. `R3-BUG-08`: Thêm cờ `DEMO_OTP_ENABLED` ở backend và chặn `"123456"` ở bản `release`.
  4. `R3-BUG-05`: Chốt và sửa trần chuyển sạp `115%` (hoặc giữ `120%` nếu nhóm thống nhất bằng văn bản).
  5. Sửa `backend/pom.xml` để `backend/build.py` chạy được không lỗi thiếu JUnit.
- **5 điểm nhóm cần chốt bằng văn bản trước buổi bảo vệ:**
  1. Hoa hồng mặc định (5% hay 10%).
  2. Chính sách hoàn phụ phí điểm dừng (`3.000đ`) khi hủy 1 sạp.
  3. Quy tắc `115%` (hold dòng khi chuyển sạp) so với `120%` (lọc sạp ban đầu).
  4. Cập nhật `README.md` sang kiến trúc **PostgreSQL + HTTP polling** thay cho Firestore.
  5. Quy trình bật `DEMO_OTP_ENABLED` khi demo bảo vệ (và tắt ở production).

---

## 7. DANH SÁCH FILE QA ĐÃ THÊM & TRẠNG THÁI GIT
- **File tài liệu & log QA đã thêm (không sửa file production):**
  - `docs/QA_ROUND5_REPORT.md`
  - `docs/qa-evidence/gradle-round5.log`
  - `docs/qa-evidence/backend-build-round5.log`
  - `docs/qa-evidence/integration-round5.log`
  - `docs/qa-evidence/qa-round4-api-round5.log`
  - `docs/qa-evidence/prepare-utf8-round5.log`
  - `docs/qa-evidence/round4-live-api-audit.log`
- **Commit đang kiểm thử:** `7463b7e` (`develop`, đồng bộ với `origin/fix/linh-qa-business-logic` `002d4c3` qua PR #81).
