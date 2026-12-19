package com.example.grocergo.ui.common;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.service.ImageUploadService;
import com.example.grocergo.service.ImageUploadService.BatchUploadResult;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Điều phối mở máy ảnh / thư viện thiết bị để chọn một hoặc nhiều ảnh theo từng nhóm nghiệp vụ,
 * sau đó ủy quyền toàn bộ xử lý (kiểm tra, EXIF, resize, nén, lưu nội bộ) cho {@link ImageUploadService}.
 */
public final class OrderPhotoPicker {
    private static final int PICK_ORDER_PHOTO = 31;
    private static final int TAKE_ORDER_PHOTO = 32;
    private static final int READ = Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private static final int CAMERA_ACCESS = READ | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private static final String STATE_REQUEST_ID = "photoRequestId";
    private static final String STATE_ORDER_ID = "photoOrderId";
    private static final String STATE_STOP_INDEX = "photoStopIndex";
    private static final String STATE_CATEGORY = "photoCategory";
    private static final String STATE_LINE_INDEX = "photoLine";
    private static final String STATE_REPLACE = "photoReplace";
    private static final String STATE_MAX_COUNT = "photoMaxCount";
    private static final String STATE_CAMERA_OUTPUT = "cameraOutput";

    /**
     * Ngữ cảnh bất biến gắn với mỗi lượt mở bộ chọn ảnh để bảo đảm callback bất đồng bộ
     * luôn đối chiếu đúng đơn hàng, đúng nhóm ảnh và đúng dòng món ban đầu.
     */
    public static final class PickRequest {
        public final String requestId;
        public final int orderNumber;
        public final int stopIndex;
        public final ImageCategory category;
        public final int lineIndex;
        public final boolean replaceExisting;
        public final int maxCount;

        PickRequest(String requestId, int orderNumber, int stopIndex, ImageCategory category,
                int lineIndex, boolean replaceExisting, int maxCount) {
            this.requestId = requestId;
            this.orderNumber = orderNumber;
            this.stopIndex = stopIndex;
            this.category = category;
            this.lineIndex = lineIndex;
            this.replaceExisting = replaceExisting;
            this.maxCount = maxCount;
        }
    }

    public interface Listener {
        void onPhotosProcessed(PickRequest request, BatchUploadResult result);
    }

    private final Activity activity;
    private final Context appContext;
    private final MarketViews ui;
    private final ImageUploadService imageUploadService;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private PickRequest pendingRequest;
    private Uri cameraOutput;

    public OrderPhotoPicker(Activity activity, MarketViews ui, ImageUploadService imageUploadService) {
        this.activity = activity;
        this.appContext = activity.getApplicationContext();
        this.ui = ui;
        this.imageUploadService = imageUploadService;
    }

    public void restoreState(Bundle state) {
        if (state == null) return;
        String requestId = state.getString(STATE_REQUEST_ID, "");
        if (!requestId.isEmpty()) {
            ImageCategory category = ImageCategory.fromKey(state.getString(STATE_CATEGORY, ImageCategory.SCALE.name()));
            pendingRequest = new PickRequest(
                requestId,
                state.getInt(STATE_ORDER_ID),
                state.getInt(STATE_STOP_INDEX, -1),
                category,
                state.getInt(STATE_LINE_INDEX, -1),
                state.getBoolean(STATE_REPLACE, true),
                state.getInt(STATE_MAX_COUNT, category.maxCount())
            );
        }
        String pendingPhoto = state.getString(STATE_CAMERA_OUTPUT, "");
        if (!pendingPhoto.isEmpty()) cameraOutput = Uri.parse(pendingPhoto);
    }

    public void saveState(Bundle state) {
        if (state == null) return;
        if (pendingRequest != null) {
            state.putString(STATE_REQUEST_ID, pendingRequest.requestId);
            state.putInt(STATE_ORDER_ID, pendingRequest.orderNumber);
            state.putInt(STATE_STOP_INDEX, pendingRequest.stopIndex);
            state.putString(STATE_CATEGORY, pendingRequest.category.name());
            state.putInt(STATE_LINE_INDEX, pendingRequest.lineIndex);
            state.putBoolean(STATE_REPLACE, pendingRequest.replaceExisting);
            state.putInt(STATE_MAX_COUNT, pendingRequest.maxCount);
        }
        if (cameraOutput != null) {
            state.putString(STATE_CAMERA_OUTPUT, cameraOutput.toString());
        }
    }

    public void chooseScalePhotos(int orderNumber, int stopIndex, int lineIndex,
            int remainingSlots, boolean replaceExisting) {
        choose(orderNumber, stopIndex, ImageCategory.SCALE, lineIndex, remainingSlots, replaceExisting);
    }

    public void chooseHandoverPhotos(int orderNumber, int remainingSlots, boolean replaceExisting) {
        choose(orderNumber, -1, ImageCategory.HANDOVER, -1, remainingSlots, replaceExisting);
    }

    public void chooseComplaintPhotos(int orderNumber, int remainingSlots, boolean replaceExisting) {
        choose(orderNumber, -1, ImageCategory.COMPLAINT, -1, remainingSlots, replaceExisting);
    }

    public void chooseReviewPhotos(
            int orderNumber, int targetIndex, int remainingSlots, boolean replaceExisting) {
        int maxCount = Math.max(1, Math.min(remainingSlots, ImageCategory.REVIEW.maxCount()));
        PickRequest request =
                new PickRequest(
                        UUID.randomUUID().toString(),
                        orderNumber,
                        -1,
                        ImageCategory.REVIEW,
                        targetIndex,
                        replaceExisting,
                        maxCount);
        openSource(request, false);
    }

    /**
     * Hiển thị hộp thoại chọn nguồn ảnh (chụp ảnh hoặc thư viện thiết bị).
     */
    public void choose(int orderNumber, int stopIndex, ImageCategory category, int lineIndex,
            int remainingSlots, boolean replaceExisting) {
        int maxCount = Math.max(1, Math.min(remainingSlots, category.maxCount()));
        PickRequest request = new PickRequest(
            UUID.randomUUID().toString(),
            orderNumber,
            stopIndex,
            category,
            (category == ImageCategory.SCALE || category == ImageCategory.REVIEW) ? lineIndex : -1,
            replaceExisting,
            maxCount
        );
        String galleryLabel = maxCount > 1
            ? "Chọn ảnh từ thư viện (tối đa " + maxCount + " ảnh)"
            : "Chọn ảnh từ thư viện";
        ui.pick(category.displayLabel(), new String[]{"Chụp ảnh", galleryLabel}, -1,
            option -> openSource(request, option == 0));
    }

    @SuppressWarnings("deprecation")
    private void openSource(PickRequest request, boolean camera) {
        // Dọn file tạm camera cũ nếu còn sót từ phiên chưa hoàn tất
        OrderPhotoProvider.discardPhoto(appContext, takeCameraOutput());
        pendingRequest = request;
        if (camera) {
            try {
                activity.startActivityForResult(cameraIntent(), TAKE_ORDER_PHOTO);
            } catch (ActivityNotFoundException missing) {
                pendingRequest = null;
                OrderPhotoProvider.discardPhoto(appContext, takeCameraOutput());
                toast("Thiết bị chưa có ứng dụng camera.");
            } catch (IOException | SecurityException unavailable) {
                pendingRequest = null;
                OrderPhotoProvider.discardPhoto(appContext, takeCameraOutput());
                toast("Không mở được camera. Hãy chọn ảnh từ thư viện.");
            }
            return;
        }
        openGalleryWithFallback(request.maxCount);
    }

    /**
     * Ưu tiên Photo Picker chuẩn hệ thống trên Android 13+ khi thiết bị hỗ trợ,
     * đồng thời tự động dự phòng sang {@link Intent#ACTION_OPEN_DOCUMENT} nếu không khả dụng.
     */
    @SuppressWarnings("deprecation")
    private void openGalleryWithFallback(int maxCount) {
        if (Build.VERSION.SDK_INT >= 33) {
            Intent photoPicker = buildPhotoPickerIntent(maxCount);
            if (photoPicker.resolveActivity(activity.getPackageManager()) != null) {
                try {
                    activity.startActivityForResult(photoPicker, PICK_ORDER_PHOTO);
                    return;
                } catch (ActivityNotFoundException | SecurityException ignored) {
                    // Dự phòng xuống ACTION_OPEN_DOCUMENT bên dưới
                }
            }
        }
        try {
            activity.startActivityForResult(openDocumentIntent(maxCount), PICK_ORDER_PHOTO);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            pendingRequest = null;
            toast("Thiết bị chưa có ứng dụng chọn ảnh.");
        }
    }

    private static Intent buildPhotoPickerIntent(int maxCount) {
        if (Build.VERSION.SDK_INT < 33) {
            return openDocumentIntent(maxCount);
        }
        Intent intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
        intent.setType("image/*");
        intent.addFlags(READ);
        if (maxCount > 1) {
            int limit = Math.min(maxCount, MediaStore.getPickImagesMaxLimit());
            if (limit > 1) {
                intent.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, limit);
            }
        }
        return intent;
    }

    private static Intent openDocumentIntent(int maxCount) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*")
            .addFlags(READ);
        if (maxCount > 1) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        return intent;
    }

    private Intent cameraIntent() throws IOException {
        cameraOutput = OrderPhotoProvider.createPhoto(activity);
        Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, cameraOutput);
        capture.setClipData(ClipData.newRawUri("Ảnh đơn hàng", cameraOutput));
        return capture.addFlags(CAMERA_ACCESS);
    }

    private Uri takeCameraOutput() {
        Uri output = cameraOutput;
        cameraOutput = null;
        if (output != null) {
            try {
                activity.revokeUriPermission(output, CAMERA_ACCESS);
            } catch (RuntimeException ignored) {
                // Bỏ qua nếu quyền đã hết hạn
            }
        }
        return output;
    }

    /**
     * Tiếp nhận kết quả trả về từ hệ thống, chụp lại ngữ cảnh {@link PickRequest} hiện tại và đẩy
     * toàn bộ bước xử lý sang {@link ImageUploadService} trên luồng nền.
     *
     * @return {@code true} nếu requestCode thuộc bộ chọn ảnh này
     */
    public boolean handleActivityResult(int requestCode, int resultCode, Intent response,
            Function<PickRequest, Set<String>> existingPathsLookup, Listener listener) {
        if (requestCode != PICK_ORDER_PHOTO && requestCode != TAKE_ORDER_PHOTO) {
            return false;
        }
        PickRequest request = pendingRequest;
        pendingRequest = null;
        Uri captured = requestCode == TAKE_ORDER_PHOTO ? takeCameraOutput() : null;

        if (resultCode != Activity.RESULT_OK || request == null) {
            OrderPhotoProvider.discardPhoto(appContext, captured);
            return true;
        }

        List<Uri> pickedUris = requestCode == TAKE_ORDER_PHOTO
            ? readCameraUri(captured)
            : extractGalleryUris(response);
        if (pickedUris.isEmpty()) {
            OrderPhotoProvider.discardPhoto(appContext, captured);
            if (requestCode == TAKE_ORDER_PHOTO) {
                toast("Không đọc được ảnh vừa chụp. Hãy thử lại.");
            }
            return true;
        }

        Set<String> existingPaths = (!request.replaceExisting && existingPathsLookup != null)
            ? existingPathsLookup.apply(request)
            : Collections.emptySet();

        worker.execute(() -> {
            BatchUploadResult batch;
            try {
                Set<String> existingHashes = request.replaceExisting
                    ? Collections.emptySet()
                    : imageUploadService.hashesOfStoredImages(existingPaths);
                batch = imageUploadService.processAndStoreAll(pickedUris, request.category, request.maxCount, existingHashes);
            } finally {
                // Luôn dọn file tạm gốc của camera ngay sau khi ImageUploadService đã xử lý xong
                OrderPhotoProvider.discardPhoto(appContext, captured);
            }

            mainHandler.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    // Activity đã đóng trước khi xử lý xong -> dọn ngay file mới lưu tránh rò rỉ bộ nhớ
                    imageUploadService.deleteStoredImages(batch.savedPaths());
                    return;
                }
                if (listener != null) {
                    listener.onPhotosProcessed(request, batch);
                }
            });
        });
        return true;
    }

    private List<Uri> readCameraUri(Uri captured) {
        if (captured == null || !OrderPhotoProvider.hasPhoto(appContext, captured)) {
            return Collections.emptyList();
        }
        return Collections.singletonList(captured);
    }

    private static List<Uri> extractGalleryUris(Intent response) {
        if (response == null) return Collections.emptyList();
        List<Uri> uris = new ArrayList<>();
        ClipData clipData = response.getClipData();
        if (clipData != null && clipData.getItemCount() > 0) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                ClipData.Item item = clipData.getItemAt(i);
                if (item != null && item.getUri() != null) {
                    uris.add(item.getUri());
                }
            }
        }
        if (uris.isEmpty() && response.getData() != null) {
            uris.add(response.getData());
        }
        return uris;
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}
