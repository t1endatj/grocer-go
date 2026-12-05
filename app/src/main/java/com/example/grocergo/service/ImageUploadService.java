package com.example.grocergo.service;

import android.net.Uri;
import java.util.function.Consumer;

/**
 * Dịch vụ upload ảnh dùng chung cho ảnh đồng hồ cân (UC09),
 * ảnh bàn giao chuyến (UC11) và ảnh bằng chứng khiếu nại (UC07).
 */
public final class ImageUploadService {
    private ImageUploadService() {}

    public interface UploadCallback {
        void onSuccess(String imageUrl);
        void onError(Exception error);
    }

    public static void uploadImage(Uri localUri, String folder, Consumer<String> onSuccess, Consumer<Exception> onError) {
        if (localUri == null) {
            onError.accept(new IllegalArgumentException("Image URI must not be null"));
            return;
        }
        onSuccess.accept(localUri.toString());
    }
}
