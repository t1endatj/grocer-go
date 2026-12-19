# Tệp lưu trữ cũ (Legacy)

## `firestore.rules`

Tệp `firestore.rules` là di sản từ giai đoạn thiết kế ban đầu khi nhóm dự kiến dùng Firebase Firestore.

**Kiến trúc thực tế hiện tại của GrocerGo:**
- Ứng dụng Android (Java/XML) giao tiếp qua REST API (`backend/src/main/java/com/example/grocergo/backend/Server.java`) với cơ sở dữ liệu **PostgreSQL** và cơ chế đồng bộ HTTP polling (`RemoteActions.java`).
- Ứng dụng **không sử dụng Firebase/Firestore**.
- Toàn bộ phân quyền thực tế (vai trò `CUSTOMER`, `SELLER`, `DRIVER`, `ADMIN`, phạm vi nhìn thấy đơn/ví/khiếu nại/chuyến, danh sách trường được phép ghi và kiểm tra hạn khiếu nại 2 giờ bằng đồng hồ server) được thực thi tại `Server.java` và kiểm chứng bằng `backend/src/test/java/com/example/grocergo/backend/ServerAuthMatrixTest.java` cùng `backend/tests/integration.py`.
