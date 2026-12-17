package com.example.grocergo.ui.common;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import com.example.grocergo.service.ImageCategory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import static com.example.grocergo.ui.common.MarketViews.get;

/**
 * Mô hình dữ liệu 3 nhóm ảnh của đơn hàng (ảnh đồng hồ cân theo từng dòng món, ảnh bàn giao,
 * ảnh khiếu nại) kèm tiện ích đọc và hiển thị ảnh xem trước an toàn trên luồng nền.
 */
public final class OrderPhotos {
    private static final int PREVIEW_SIZE = 768;
    private static final ExecutorService PREVIEWS = Executors.newFixedThreadPool(2);

    // Ảnh đồng hồ cân tách biệt theo từng lineIndex (0 .. lineCount - 1)
    private final List<List<String>> scalePhotos;
    private final boolean[] legacyScaleProofs;
    private final List<String> handoverPhotos = new ArrayList<>();
    private final List<String> complaintPhotos = new ArrayList<>();
    private final List<String> reviewPhotos = new ArrayList<>();
    // Cờ chỉ đọc tương thích dữ liệu JSON cũ (complaintPhoto: true), không tạo đường dẫn giả
    private boolean legacyComplaintFlag;

    public OrderPhotos(int lineCount) {
        int safeCount = Math.max(0, lineCount);
        this.scalePhotos = new ArrayList<>(safeCount);
        for (int i = 0; i < safeCount; i++) {
            this.scalePhotos.add(new ArrayList<>());
        }
        this.legacyScaleProofs = new boolean[safeCount];
    }

    public int lineCount() {
        return scalePhotos.size();
    }

    private boolean validLine(int lineIndex) {
        return lineIndex >= 0 && lineIndex < scalePhotos.size();
    }

    // --- Nhóm 1: Ảnh đồng hồ cân theo từng lineIndex ---

    public List<String> scalePhotos(int lineIndex) {
        if (!validLine(lineIndex)) return Collections.emptyList();
        return Collections.unmodifiableList(scalePhotos.get(lineIndex));
    }

    public String primaryScalePhoto(int lineIndex) {
        if (!validLine(lineIndex)) return "";
        List<String> list = scalePhotos.get(lineIndex);
        return list.isEmpty() ? "" : list.get(0);
    }

    public boolean hasScalePhoto(int lineIndex) {
        if (!validLine(lineIndex)) return false;
        return !scalePhotos.get(lineIndex).isEmpty() || legacyScaleProofs[lineIndex];
    }

    public boolean hasLegacyScaleFlagOnly(int lineIndex) {
        return validLine(lineIndex) && scalePhotos.get(lineIndex).isEmpty() && legacyScaleProofs[lineIndex];
    }

    public void setLegacyScaleProof(int lineIndex, boolean flag) {
        if (validLine(lineIndex)) {
            legacyScaleProofs[lineIndex] = flag;
        }
    }

    /**
     * Thay toàn bộ danh sách ảnh đồng hồ cân của một dòng món và trả về các đường dẫn cũ bị thay thế.
     */
    public List<String> replaceScalePhotos(int lineIndex, List<String> newPaths) {
        if (!validLine(lineIndex)) return Collections.emptyList();
        List<String> target = scalePhotos.get(lineIndex);
        List<String> previous = new ArrayList<>(target);
        target.clear();
        appendDistinctLimited(target, newPaths, ImageCategory.SCALE.maxCount());
        legacyScaleProofs[lineIndex] = !target.isEmpty();
        return removedEntries(previous, target);
    }

    /**
     * Thêm ảnh đồng hồ cân vào đúng dòng món {@code lineIndex} (không vượt giới hạn tối đa).
     */
    public List<String> addScalePhotos(int lineIndex, List<String> newPaths) {
        if (!validLine(lineIndex)) return Collections.emptyList();
        List<String> target = scalePhotos.get(lineIndex);
        List<String> added = appendDistinctLimited(target, newPaths, ImageCategory.SCALE.maxCount());
        if (!target.isEmpty()) legacyScaleProofs[lineIndex] = true;
        return added;
    }

    /**
     * Xóa toàn bộ ảnh cân của duy nhất một dòng món (ví dụ khi báo hết hàng dòng đó).
     */
    public List<String> clearScalePhotos(int lineIndex) {
        if (!validLine(lineIndex)) return Collections.emptyList();
        List<String> target = scalePhotos.get(lineIndex);
        List<String> removed = new ArrayList<>(target);
        target.clear();
        legacyScaleProofs[lineIndex] = false;
        return removed;
    }

    // --- Nhóm 2: Ảnh bàn giao của tài xế ---

    public List<String> handoverPhotos() {
        return Collections.unmodifiableList(handoverPhotos);
    }

    public String primaryHandoverPhoto() {
        return handoverPhotos.isEmpty() ? "" : handoverPhotos.get(0);
    }

    public boolean hasHandoverPhoto() {
        return !handoverPhotos.isEmpty();
    }

    public List<String> replaceHandoverPhotos(List<String> newPaths) {
        List<String> previous = new ArrayList<>(handoverPhotos);
        handoverPhotos.clear();
        appendDistinctLimited(handoverPhotos, newPaths, ImageCategory.HANDOVER.maxCount());
        return removedEntries(previous, handoverPhotos);
    }

    public List<String> addHandoverPhotos(List<String> newPaths) {
        return appendDistinctLimited(handoverPhotos, newPaths, ImageCategory.HANDOVER.maxCount());
    }

    // --- Nhóm 3: Ảnh bằng chứng khiếu nại của khách hàng ---

    public List<String> complaintPhotos() {
        return Collections.unmodifiableList(complaintPhotos);
    }

    public boolean hasComplaintPhoto() {
        return !complaintPhotos.isEmpty() || legacyComplaintFlag;
    }

    public boolean hasLegacyComplaintFlagOnly() {
        return complaintPhotos.isEmpty() && legacyComplaintFlag;
    }

    public void setLegacyComplaintFlag(boolean flag) {
        this.legacyComplaintFlag = flag;
    }

    public List<String> replaceComplaintPhotos(List<String> newPaths) {
        List<String> previous = new ArrayList<>(complaintPhotos);
        complaintPhotos.clear();
        appendDistinctLimited(complaintPhotos, newPaths, ImageCategory.COMPLAINT.maxCount());
        if (!complaintPhotos.isEmpty()) legacyComplaintFlag = false;
        return removedEntries(previous, complaintPhotos);
    }

    public List<String> addComplaintPhotos(List<String> newPaths) {
        List<String> added = appendDistinctLimited(complaintPhotos, newPaths, ImageCategory.COMPLAINT.maxCount());
        if (!complaintPhotos.isEmpty()) legacyComplaintFlag = false;
        return added;
    }

    // --- Nhóm 4: Ảnh đánh giá đơn hàng của khách hàng ---

    public List<String> reviewPhotos() {
        return Collections.unmodifiableList(reviewPhotos);
    }

    public boolean hasReviewPhoto() {
        return !reviewPhotos.isEmpty();
    }

    public List<String> replaceReviewPhotos(List<String> newPaths) {
        List<String> previous = new ArrayList<>(reviewPhotos);
        reviewPhotos.clear();
        appendDistinctLimited(reviewPhotos, newPaths, ImageCategory.REVIEW.maxCount());
        return removedEntries(previous, reviewPhotos);
    }

    public List<String> addReviewPhotos(List<String> newPaths) {
        return appendDistinctLimited(reviewPhotos, newPaths, ImageCategory.REVIEW.maxCount());
    }

    // --- Tiện ích chung theo ImageCategory ---

    public List<String> photosFor(ImageCategory category, int lineIndex) {
        if (category == null) return Collections.emptyList();
        switch (category) {
            case SCALE: return scalePhotos(lineIndex);
            case HANDOVER: return handoverPhotos();
            case COMPLAINT: return complaintPhotos();
            case REVIEW: return reviewPhotos();
            default: return Collections.emptyList();
        }
    }

    public int remainingSlots(ImageCategory category, int lineIndex, boolean replaceExisting) {
        if (category == null) return 0;
        if (replaceExisting) return category.maxCount();
        return Math.max(0, category.maxCount() - photosFor(category, lineIndex).size());
    }

    public Set<String> allPhotoPaths() {
        Set<String> all = new LinkedHashSet<>();
        for (List<String> group : scalePhotos) {
            for (String path : group) if (!path.isEmpty()) all.add(path);
        }
        for (String path : handoverPhotos) if (!path.isEmpty()) all.add(path);
        for (String path : complaintPhotos) if (!path.isEmpty()) all.add(path);
        for (String path : reviewPhotos) if (!path.isEmpty()) all.add(path);
        return all;
    }

    private static List<String> appendDistinctLimited(List<String> target, List<String> additions, int limit) {
        if (additions == null || additions.isEmpty() || limit <= 0) return Collections.emptyList();
        List<String> added = new ArrayList<>();
        for (String raw : additions) {
            if (target.size() >= limit) break;
            if (raw == null) continue;
            String cleaned = raw.trim();
            if (cleaned.isEmpty() || target.contains(cleaned)) continue;
            target.add(cleaned);
            added.add(cleaned);
        }
        return added;
    }

    private static List<String> removedEntries(List<String> previous, List<String> current) {
        List<String> removed = new ArrayList<>();
        for (String item : previous) {
            if (!current.contains(item)) removed.add(item);
        }
        return removed;
    }

    // --- Tiện ích hiển thị ảnh xem trước trên luồng nền ---

    public static void show(MarketViews ui, LinearLayout target, String source, String label) {
        show(ui, target, source, label, readable -> {});
    }

    public static void show(MarketViews ui, LinearLayout target, String source, String label, Consumer<Boolean> onRead) {
        if (source == null || source.trim().isEmpty()) return;
        View preview = ui.inflate(R.layout.view_order_photo, target);
        ImageView image = get(preview, R.id.photo);
        TextView status = get(preview, R.id.note);
        image.setContentDescription(label);
        ui.append(target, preview, 8);
        Context context = target.getContext().getApplicationContext();
        PREVIEWS.execute(() -> {
            Bitmap bitmap = readPreview(context, source);
            preview.post(() -> {
                if (bitmap == null) {
                    status.setText("Ảnh đã đính kèm hiện không mở được.");
                    status.setVisibility(View.VISIBLE);
                    image.setVisibility(View.GONE);
                } else {
                    status.setVisibility(View.GONE);
                    image.setImageBitmap(bitmap);
                    image.setVisibility(View.VISIBLE);
                }
                if (onRead != null) onRead.accept(bitmap != null);
            });
        });
    }

    public static void showList(MarketViews ui, LinearLayout target, List<String> sources, String labelPrefix) {
        showList(ui, target, sources, labelPrefix, null);
    }

    /**
     * Hiển thị danh sách nhiều ảnh cho cùng một nhóm và báo về {@code onAnyReadable} ngay khi có
     * ít nhất một ảnh đọc được (hoặc {@code false} nếu toàn bộ ảnh rỗng / không mở được).
     */
    public static void showList(MarketViews ui, LinearLayout target, List<String> sources,
            String labelPrefix, Consumer<Boolean> onAnyReadable) {
        List<String> validSources = new ArrayList<>();
        if (sources != null) {
            for (String item : sources) {
                if (item != null && !item.trim().isEmpty()) validSources.add(item.trim());
            }
        }
        if (validSources.isEmpty()) {
            if (onAnyReadable != null) onAnyReadable.accept(false);
            return;
        }
        AtomicInteger pending = new AtomicInteger(validSources.size());
        AtomicBoolean anyReadable = new AtomicBoolean(false);
        for (int i = 0; i < validSources.size(); i++) {
            String label = validSources.size() == 1 ? labelPrefix : labelPrefix + " " + (i + 1) + "/" + validSources.size();
            show(ui, target, validSources.get(i), label, readable -> {
                if (readable && anyReadable.compareAndSet(false, true)) {
                    if (onAnyReadable != null) onAnyReadable.accept(true);
                }
                if (pending.decrementAndGet() == 0 && !anyReadable.get()) {
                    if (onAnyReadable != null) onAnyReadable.accept(false);
                }
            });
        }
    }

    // Hỗ trợ cả đường dẫn file nội bộ, URL từ xa (https://...) lẫn content:// URI dữ liệu cũ
    private static Bitmap readPreview(Context context, String source) {
        try {
            String trimmed = source.trim();
            if (isHttpUrl(trimmed)) {
                return decodeRemoteThumbnail(trimmed);
            }
            if (isLocalFilePath(trimmed)) {
                String path = trimmed.startsWith("file://") ? trimmed.substring("file://".length()) : trimmed;
                File file = new File(path);
                if (!file.isFile() || file.length() <= 0) return null;
                return decodeFileThumbnail(file);
            }
            return decodeUriThumbnail(context, Uri.parse(trimmed));
        } catch (IOException | OutOfMemoryError | RuntimeException unavailable) {
            return null;
        }
    }

    private static boolean isHttpUrl(String source) {
        String lower = source.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static boolean isLocalFilePath(String source) {
        return source.startsWith("/") || source.startsWith("file://") || !source.contains("://");
    }

    private static Bitmap decodeRemoteThumbnail(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(12000);
        connection.setInstanceFollowRedirects(true);
        try {
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) return null;
            byte[] bytes;
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[8192];
                int read;
                int total = 0;
                while ((read = input.read(chunk)) != -1) {
                    total += read;
                    if (total > 4 * 1024 * 1024) return null;
                    buffer.write(chunk, 0, read);
                }
                bytes = buffer.toByteArray();
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } finally {
            connection.disconnect();
        }
    }

    private static Bitmap decodeFileThumbnail(File file) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),
                (decoder, info, src) -> decoder.setTargetSampleSize(
                    sampleSize(info.getSize().getWidth(), info.getSize().getHeight())));
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    private static Bitmap decodeUriThumbnail(Context context, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri),
                (decoder, info, src) -> decoder.setTargetSampleSize(
                    sampleSize(info.getSize().getWidth(), info.getSize().getHeight())));
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) return null;
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inJustDecodeBounds = false;
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight);
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) return null;
            return BitmapFactory.decodeStream(input, null, options);
        }
    }

    private static int sampleSize(int width, int height) {
        int size = 1;
        for (int longest = Math.max(width, height); longest > PREVIEW_SIZE; longest /= 2) size *= 2;
        return size;
    }
}
