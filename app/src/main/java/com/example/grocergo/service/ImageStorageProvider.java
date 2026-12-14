package com.example.grocergo.service;

import java.io.IOException;
import java.util.Set;

/**
 * Giao diện trừu tượng hóa nơi lưu trữ ảnh sau khi đã xử lý (resize, xoay EXIF, nén).
 *
 * <p>Phiên bản hiện tại sử dụng {@link LocalImageStorageProvider} để lưu trong vùng lưu trữ nội bộ.
 * Khi cần mở rộng lên backend cloud (ví dụ Firebase Storage hoặc Cloudinary), chỉ cần tạo một
 * implementation mới (như {@code FirebaseImageStorageProvider} hoặc
 * {@code CloudinaryImageStorageProvider}) mà không cần thay đổi logic gọi của UI hay
 * {@link ImageUploadService}.
 */
public interface ImageStorageProvider {

    /**
     * Mã định danh ngắn của provider (ví dụ: "local", "firebase", "cloudinary").
     */
    String providerId();

    /**
     * Lưu dữ liệu ảnh đã nén và trả về tham chiếu ổn định (đường dẫn nội bộ hoặc URL từ xa).
     *
     * @param imageBytes dữ liệu nhị phân của ảnh đã xử lý
     * @param category nhóm nghiệp vụ ảnh
     * @param preferredExtension phần mở rộng mong muốn (ví dụ "jpg")
     * @return đường dẫn hoặc tham chiếu ảnh đã lưu
     * @throws IOException nếu không thể lưu ảnh
     */
    String store(byte[] imageBytes, ImageCategory category, String preferredExtension) throws IOException;

    /**
     * Kiểm tra tham chiếu ảnh có đang tồn tại và đọc được hay không.
     */
    boolean exists(String storedRef);

    /**
     * Kiểm tra tham chiếu có thuộc vùng quản lý của provider này không.
     * Dùng để bảo đảm cơ chế dọn dẹp không xóa nhầm URI ngoài ứng dụng.
     */
    boolean isManaged(String storedRef);

    /**
     * Xóa một ảnh thuộc vùng quản lý của provider.
     *
     * @return {@code true} nếu file đã được xóa
     */
    boolean delete(String storedRef);

    /**
     * Dọn các file ảnh mồ côi không còn nằm trong tập tham chiếu đang hoạt động.
     *
     * @param activeRefs tập các tham chiếu ảnh vẫn đang gắn với dữ liệu ứng dụng
     * @param minAgeMs tuổi tối thiểu của file (ms) trước khi đủ điều kiện xóa để tránh xung đột với ảnh đang xử lý
     * @return số lượng file đã xóa
     */
    int deleteUnreferenced(Set<String> activeRefs, long minAgeMs);

    /**
     * Tính mã băm SHA-256 (hex) của ảnh đã lưu để hỗ trợ kiểm tra ảnh trùng lặp.
     * Trả về chuỗi rỗng nếu không đọc được.
     */
    String computeSha256(String storedRef);
}
