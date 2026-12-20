package com.example.grocergo.service;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Dịch vụ xử lý và lưu trữ ảnh dùng chung cho toàn ứng dụng.
 *
 * <p>Thiết kế độc lập hoàn toàn với tầng UI và model đơn hàng: chỉ tiếp nhận URI, kiểm tra hợp lệ,
 * xoay theo EXIF, resize giữ nguyên tỷ lệ khung hình, nén JPEG, loại trừ ảnh trùng theo SHA-256
 * và ủy quyền lưu trữ cho {@link ImageStorageProvider}.
 */
public final class ImageUploadService {

    /** Dung lượng tối đa của ảnh đầu vào (15 MB). */
    public static final long MAX_INPUT_BYTES = 15L * 1024L * 1024L;
    /** Cạnh dài tối đa sau khi resize (1280 px). */
    public static final int MAX_DIMENSION_PX = 1280;
    /** Mục tiêu dung lượng đầu ra sau nén (800 KB). */
    public static final int TARGET_OUTPUT_BYTES = 800 * 1024;
    /** Ngưỡng cứng dung lượng đầu ra sau nén (1.5 MB). */
    public static final int MAX_OUTPUT_BYTES = 1536 * 1024;
    /** Các mức chất lượng nén JPEG giảm dần cho đến khi đạt dung lượng mục tiêu. */
    static final int[] COMPRESSION_QUALITIES = {82, 70, 58, 45};

    private static final Set<String> SUPPORTED_MIME_TYPES = Collections.unmodifiableSet(new HashSet<>(
        Arrays.asList("image/jpeg", "image/jpg", "image/png", "image/webp", "image/heif", "image/heic")
    ));

    public enum ErrorCode {
        NONE,
        EMPTY_OR_UNREADABLE,
        INVALID_FORMAT,
        FILE_TOO_LARGE,
        DECODE_FAILED,
        COMPRESSION_LIMIT_EXCEEDED,
        DUPLICATE_IMAGE,
        STORAGE_ERROR,
        LIMIT_REACHED
    }

    /** Kết quả xử lý cho từng ảnh đơn lẻ. */
    public static final class UploadResult {
        public final boolean success;
        public final String storedPath;
        public final String contentSha256;
        public final int width;
        public final int height;
        public final int sizeBytes;
        public final ErrorCode errorCode;
        public final String errorMessage;
        public final String sourceRef;

        private UploadResult(boolean success, String storedPath, String contentSha256, int width, int height,
                int sizeBytes, ErrorCode errorCode, String errorMessage, String sourceRef) {
            this.success = success;
            this.storedPath = storedPath == null ? "" : storedPath;
            this.contentSha256 = contentSha256 == null ? "" : contentSha256;
            this.width = width;
            this.height = height;
            this.sizeBytes = sizeBytes;
            this.errorCode = errorCode == null ? ErrorCode.NONE : errorCode;
            this.errorMessage = errorMessage == null ? "" : errorMessage;
            this.sourceRef = sourceRef == null ? "" : sourceRef;
        }

        public static UploadResult ok(String storedPath, String sha256, int width, int height, int sizeBytes, String sourceRef) {
            return new UploadResult(true, storedPath, sha256, width, height, sizeBytes, ErrorCode.NONE, "", sourceRef);
        }

        public static UploadResult fail(ErrorCode code, String message, String sourceRef) {
            return new UploadResult(false, "", "", 0, 0, 0, code, message, sourceRef);
        }
    }

    /** Kết quả xử lý cho một đợt chọn 1 hoặc nhiều ảnh. */
    public static final class BatchUploadResult {
        private final List<UploadResult> results;
        private final List<String> savedPaths;
        private final List<String> savedHashes;
        public final int duplicateCount;
        public final int failedCount;
        public final int skippedLimitCount;
        public final String firstErrorMessage;

        BatchUploadResult(List<UploadResult> results, List<String> savedPaths, List<String> savedHashes,
                int duplicateCount, int failedCount, int skippedLimitCount, String firstErrorMessage) {
            this.results = Collections.unmodifiableList(new ArrayList<>(results));
            this.savedPaths = Collections.unmodifiableList(new ArrayList<>(savedPaths));
            this.savedHashes = Collections.unmodifiableList(new ArrayList<>(savedHashes));
            this.duplicateCount = duplicateCount;
            this.failedCount = failedCount;
            this.skippedLimitCount = skippedLimitCount;
            this.firstErrorMessage = firstErrorMessage == null ? "" : firstErrorMessage;
        }

        public List<UploadResult> results() { return results; }
        public List<String> savedPaths() { return savedPaths; }
        public List<String> savedHashes() { return savedHashes; }
        public boolean hasSaved() { return !savedPaths.isEmpty(); }
        public boolean hasIssues() { return duplicateCount > 0 || failedCount > 0 || skippedLimitCount > 0; }

        /** Thông báo thân thiện ngắn gọn để tầng UI hiển thị nếu cần. */
        public String summaryMessage() {
            if (savedPaths.isEmpty()) {
                if (duplicateCount > 0 && failedCount == 0) return "Ảnh đã tồn tại trong danh sách.";
                if (skippedLimitCount > 0 && failedCount == 0) return "Đã đạt giới hạn số ảnh tối đa.";
                return firstErrorMessage.isEmpty() ? "Không thể lưu ảnh đã chọn. Hãy thử ảnh khác." : firstErrorMessage;
            }
            List<String> notes = new ArrayList<>();
            notes.add("Đã lưu " + savedPaths.size() + " ảnh");
            if (duplicateCount > 0) notes.add("bỏ qua " + duplicateCount + " ảnh trùng");
            if (failedCount > 0) notes.add(failedCount + " ảnh không hợp lệ");
            if (skippedLimitCount > 0) notes.add("vượt giới hạn " + skippedLimitCount + " ảnh");
            return String.join(" · ", notes) + ".";
        }
    }

    private final ContentResolver resolver;
    private final ImageStorageProvider storageProvider;
    private final ExecutorService executor;

    public ImageUploadService(Context context, ImageStorageProvider storageProvider) {
        this(context.getApplicationContext().getContentResolver(), storageProvider, Executors.newFixedThreadPool(2));
    }

    ImageUploadService(ContentResolver resolver, ImageStorageProvider storageProvider, ExecutorService executor) {
        if (storageProvider == null) {
            throw new IllegalArgumentException("storageProvider must not be null");
        }
        this.resolver = resolver;
        this.storageProvider = storageProvider;
        this.executor = executor == null ? Executors.newSingleThreadExecutor() : executor;
    }

    public ImageStorageProvider storageProvider() {
        return storageProvider;
    }

    /**
     * Xử lý và lưu một ảnh đơn lẻ đồng bộ (chỉ nên gọi trên luồng nền).
     */
    public UploadResult processAndStore(Uri sourceUri, ImageCategory category, Set<String> existingHashes) {
        if (sourceUri == null) {
            return UploadResult.fail(ErrorCode.EMPTY_OR_UNREADABLE, "Không tìm thấy ảnh đã chọn.", "");
        }
        String sourceRef = sourceUri.toString();
        if (resolver == null) {
            return UploadResult.fail(ErrorCode.EMPTY_OR_UNREADABLE, "Không thể đọc dữ liệu ảnh.", sourceRef);
        }

        Bitmap decoded = null;
        Bitmap transformed = null;
        try {
            long declaredSize = queryInputSize(sourceUri);
            if (declaredSize == 0L) {
                return UploadResult.fail(ErrorCode.EMPTY_OR_UNREADABLE, "File ảnh rỗng hoặc không đọc được.", sourceRef);
            }
            if (declaredSize > MAX_INPUT_BYTES) {
                return UploadResult.fail(ErrorCode.FILE_TOO_LARGE, "Ảnh vượt quá giới hạn 15 MB.", sourceRef);
            }

            // Kiểm tra nhanh metadata + kích thước thực tế bằng inJustDecodeBounds
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            long measuredBytes = inspectBounds(sourceUri, bounds);
            if (measuredBytes <= 0L) {
                return UploadResult.fail(ErrorCode.EMPTY_OR_UNREADABLE, "File ảnh rỗng hoặc không đọc được.", sourceRef);
            }
            if (measuredBytes > MAX_INPUT_BYTES) {
                return UploadResult.fail(ErrorCode.FILE_TOO_LARGE, "Ảnh vượt quá giới hạn 15 MB.", sourceRef);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || !isSupportedMimeType(bounds.outMimeType)) {
                return UploadResult.fail(ErrorCode.INVALID_FORMAT, "Định dạng ảnh không hợp lệ (hỗ trợ JPG, PNG, WEBP, HEIC).", sourceRef);
            }

            int exifOrientation = readExifOrientation(sourceUri);

            BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
            decodeOptions.inJustDecodeBounds = false;
            decodeOptions.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX);
            decodeOptions.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream input = resolver.openInputStream(sourceUri)) {
                if (input == null) {
                    return UploadResult.fail(ErrorCode.EMPTY_OR_UNREADABLE, "Không thể mở file ảnh.", sourceRef);
                }
                decoded = BitmapFactory.decodeStream(input, null, decodeOptions);
            }
            if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                return UploadResult.fail(ErrorCode.DECODE_FAILED, "File ảnh bị lỗi hoặc không giải mã được.", sourceRef);
            }

            transformed = normalizeBitmap(decoded, exifOrientation, MAX_DIMENSION_PX);
            byte[] compressed = compressWithinBudget(transformed);
            if (compressed == null || compressed.length == 0) {
                return UploadResult.fail(ErrorCode.DECODE_FAILED, "Không thể nén ảnh đã chọn.", sourceRef);
            }
            if (compressed.length > MAX_OUTPUT_BYTES) {
                return UploadResult.fail(ErrorCode.COMPRESSION_LIMIT_EXCEEDED, "Ảnh sau nén vẫn vượt quá dung lượng cho phép.", sourceRef);
            }

            String sha256 = sha256Hex(compressed);
            if (existingHashes != null && !sha256.isEmpty() && existingHashes.contains(sha256)) {
                return UploadResult.fail(ErrorCode.DUPLICATE_IMAGE, "Ảnh này đã được đính kèm trước đó.", sourceRef);
            }

            String savedPath = storageProvider.store(compressed, category, "jpg");
            return UploadResult.ok(savedPath, sha256, transformed.getWidth(), transformed.getHeight(), compressed.length, sourceRef);
        } catch (IOException | SecurityException ioError) {
            return UploadResult.fail(ErrorCode.STORAGE_ERROR, "Không đọc hoặc lưu được ảnh. Hãy thử ảnh khác.", sourceRef);
        } catch (OutOfMemoryError oom) {
            return UploadResult.fail(ErrorCode.DECODE_FAILED, "Ảnh quá lớn so với bộ nhớ thiết bị.", sourceRef);
        } catch (RuntimeException unexpected) {
            return UploadResult.fail(ErrorCode.DECODE_FAILED, "Ảnh không hợp lệ hoặc không đọc được.", sourceRef);
        } finally {
            if (transformed != null && transformed != decoded && !transformed.isRecycled()) {
                transformed.recycle();
            }
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    /**
     * Xử lý nhiều ảnh trong một lượt, khử trùng lặp URI và SHA-256, áp giới hạn số ảnh tối đa.
     */
    public BatchUploadResult processAndStoreAll(List<Uri> sourceUris, ImageCategory category,
            int maxToAccept, Set<String> existingHashes) {
        ImageCategory targetCategory = category == null ? ImageCategory.SCALE : category;
        int limit = Math.max(0, Math.min(maxToAccept, targetCategory.maxCount()));
        List<UploadResult> results = new ArrayList<>();
        List<String> savedPaths = new ArrayList<>();
        List<String> savedHashes = new ArrayList<>();
        Set<String> knownHashes = new HashSet<>();
        if (existingHashes != null) {
            for (String hash : existingHashes) {
                if (hash != null && !hash.isEmpty()) knownHashes.add(hash);
            }
        }

        int duplicateCount = 0;
        int failedCount = 0;
        int skippedLimitCount = 0;
        String firstError = "";

        if (sourceUris == null || sourceUris.isEmpty()) {
            return new BatchUploadResult(results, savedPaths, savedHashes, 0, 0, 0, "");
        }

        // Khử trùng lặp URI trong cùng một lần chọn
        LinkedHashSet<Uri> uniqueUris = new LinkedHashSet<>();
        for (Uri uri : sourceUris) {
            if (uri != null) uniqueUris.add(uri);
        }

        for (Uri uri : uniqueUris) {
            if (savedPaths.size() >= limit) {
                skippedLimitCount++;
                results.add(UploadResult.fail(ErrorCode.LIMIT_REACHED, "Đã đạt giới hạn số ảnh tối đa.", uri.toString()));
                continue;
            }
            UploadResult item = processAndStore(uri, targetCategory, knownHashes);
            results.add(item);
            if (item.success) {
                savedPaths.add(item.storedPath);
                if (!item.contentSha256.isEmpty()) {
                    savedHashes.add(item.contentSha256);
                    knownHashes.add(item.contentSha256);
                }
            } else if (item.errorCode == ErrorCode.DUPLICATE_IMAGE) {
                duplicateCount++;
            } else {
                failedCount++;
                if (firstError.isEmpty()) firstError = item.errorMessage;
            }
        }
        return new BatchUploadResult(results, savedPaths, savedHashes, duplicateCount, failedCount, skippedLimitCount, firstError);
    }

    /**
     * Xử lý nhiều ảnh bất đồng bộ trên luồng nền và trả kết quả về callback.
     */
    public void processAndStoreAllAsync(List<Uri> sourceUris, ImageCategory category,
            int maxToAccept, Set<String> existingHashes, Consumer<BatchUploadResult> callback) {
        List<Uri> snapshot = sourceUris == null ? Collections.emptyList() : new ArrayList<>(sourceUris);
        Set<String> hashSnapshot = existingHashes == null ? Collections.emptySet() : new HashSet<>(existingHashes);
        executor.execute(() -> {
            BatchUploadResult result = processAndStoreAll(snapshot, category, maxToAccept, hashSnapshot);
            if (callback != null) callback.accept(result);
        });
    }

    /**
     * Tính SHA-256 của các ảnh hiện đang gắn trong nhóm (chạy tốt trên luồng nền).
     */
    public Set<String> hashesOfStoredImages(Collection<String> storedRefs) {
        Set<String> hashes = new HashSet<>();
        if (storedRefs == null) return hashes;
        for (String ref : storedRefs) {
            if (ref == null || ref.isEmpty()) continue;
            String hash = storageProvider.computeSha256(ref);
            if (!hash.isEmpty()) hashes.add(hash);
        }
        return hashes;
    }

    public boolean deleteStoredImage(String storedRef) {
        if (storedRef == null || storedRef.isEmpty() || !storageProvider.isManaged(storedRef)) return false;
        return storageProvider.delete(storedRef);
    }

    public int deleteStoredImages(Collection<String> storedRefs) {
        if (storedRefs == null || storedRefs.isEmpty()) return 0;
        int deleted = 0;
        for (String ref : storedRefs) {
            if (deleteStoredImage(ref)) deleted++;
        }
        return deleted;
    }

    /**
     * Xóa các file đã bị thay thế nếu chúng không còn được tham chiếu ở bất kỳ đơn hàng nào khác.
     */
    public void deleteReplacedIfUnusedAsync(Collection<String> removedRefs, Set<String> stillReferenced) {
        if (removedRefs == null || removedRefs.isEmpty()) return;
        List<String> candidates = new ArrayList<>(removedRefs);
        Set<String> active = stillReferenced == null ? Collections.emptySet() : new HashSet<>(stillReferenced);
        executor.execute(() -> {
            for (String path : candidates) {
                if (path != null && !path.isEmpty() && !active.contains(path)) {
                    deleteStoredImage(path);
                }
            }
        });
    }

    public int cleanupUnreferenced(Set<String> referencedPaths, long minAgeMs) {
        return storageProvider.deleteUnreferenced(referencedPaths, minAgeMs);
    }

    public void cleanupUnreferencedAsync(Set<String> referencedPaths, long minAgeMs) {
        Set<String> active = referencedPaths == null ? Collections.emptySet() : new HashSet<>(referencedPaths);
        executor.execute(() -> storageProvider.deleteUnreferenced(active, minAgeMs));
    }

    private long queryInputSize(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (index >= 0 && !cursor.isNull(index)) {
                    return cursor.getLong(index);
                }
            }
        } catch (RuntimeException ignored) {
            // Một số provider không hỗ trợ truy vấn OpenableColumns.SIZE
        }
        try (AssetFileDescriptor descriptor = resolver.openAssetFileDescriptor(uri, "r")) {
            if (descriptor != null && descriptor.getLength() >= 0) {
                return descriptor.getLength();
            }
        } catch (IOException | RuntimeException ignored) {
            // Sẽ kiểm tra lại khi đọc luồng thực tế
        }
        return -1L;
    }

    private long inspectBounds(Uri uri, BitmapFactory.Options bounds) throws IOException {
        try (InputStream raw = resolver.openInputStream(uri)) {
            if (raw == null) return 0L;
            CountingInputStream counting = new CountingInputStream(raw, MAX_INPUT_BYTES + 1L);
            BitmapFactory.decodeStream(counting, null, bounds);
            // Đọc tiếp nếu ảnh vượt giới hạn ngay cả khi chỉ đọc header nhỏ
            if (counting.count() <= MAX_INPUT_BYTES && bounds.outWidth > 0 && bounds.outHeight > 0) {
                counting.drainToLimit();
            }
            return counting.count();
        }
    }

    private int readExifOrientation(Uri uri) {
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) return ExifInterface.ORIENTATION_NORMAL;
            ExifInterface exif = new ExifInterface(input);
            return exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (IOException | RuntimeException ignored) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    // Xoay theo EXIF và thu nhỏ đúng tỷ lệ khung hình, không phóng to ảnh nhỏ
    private static Bitmap normalizeBitmap(Bitmap source, int exifOrientation, int maxDimension) {
        int rotation = exifRotationDegrees(exifOrientation);
        boolean flipHorizontal = exifFlipHorizontal(exifOrientation);
        boolean swapped = rotation == 90 || rotation == 270;
        int orientedWidth = swapped ? source.getHeight() : source.getWidth();
        int orientedHeight = swapped ? source.getWidth() : source.getHeight();
        int[] target = calculateTargetDimensions(orientedWidth, orientedHeight, maxDimension);

        boolean needsResize = target[0] != orientedWidth || target[1] != orientedHeight;
        if (rotation == 0 && !flipHorizontal && !needsResize) {
            return source;
        }

        Matrix matrix = new Matrix();
        if (flipHorizontal) {
            matrix.postScale(-1f, 1f);
        }
        if (rotation != 0) {
            matrix.postRotate(rotation);
        }
        if (needsResize) {
            float scaleX = target[0] / (float) orientedWidth;
            float scaleY = target[1] / (float) orientedHeight;
            float scale = Math.min(scaleX, scaleY);
            matrix.postScale(scale, scale);
        }
        return Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
    }

    private static byte[] compressWithinBudget(Bitmap bitmap) {
        byte[] best = null;
        for (int quality : COMPRESSION_QUALITIES) {
            byte[] encoded = compressJpeg(bitmap, quality);
            best = encoded;
            if (encoded.length <= TARGET_OUTPUT_BYTES) {
                return encoded;
            }
        }
        if (best != null && best.length <= MAX_OUTPUT_BYTES) {
            return best;
        }
        // Nếu ảnh quá chi tiết vẫn lớn hơn ngưỡng cứng, thu nhỏ thêm 75% một lần và nén lại
        int reducedW = Math.max(1, (int) Math.round(bitmap.getWidth() * 0.75));
        int reducedH = Math.max(1, (int) Math.round(bitmap.getHeight() * 0.75));
        Bitmap smaller = Bitmap.createScaledBitmap(bitmap, reducedW, reducedH, true);
        try {
            return compressJpeg(smaller, COMPRESSION_QUALITIES[COMPRESSION_QUALITIES.length - 1]);
        } finally {
            if (smaller != bitmap && !smaller.isRecycled()) smaller.recycle();
        }
    }

    private static byte[] compressJpeg(Bitmap bitmap, int quality) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output);
        return output.toByteArray();
    }

    // --- Các hàm thuần Java hỗ trợ kiểm thử đơn vị ---

    public static boolean isSupportedMimeType(String mimeType) {
        if (mimeType == null) return false;
        return SUPPORTED_MIME_TYPES.contains(mimeType.trim().toLowerCase(Locale.ROOT));
    }

    public static int calculateInSampleSize(int width, int height, int maxDimension) {
        if (width <= 0 || height <= 0 || maxDimension <= 0) return 1;
        int sampleSize = 1;
        int longest = Math.max(width, height);
        while ((longest / (sampleSize * 2)) >= maxDimension) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    public static int[] calculateTargetDimensions(int width, int height, int maxDimension) {
        if (width <= 0 || height <= 0) return new int[]{0, 0};
        int longest = Math.max(width, height);
        if (maxDimension <= 0 || longest <= maxDimension) {
            return new int[]{width, height};
        }
        double scale = maxDimension / (double) longest;
        int newWidth = Math.max(1, (int) Math.round(width * scale));
        int newHeight = Math.max(1, (int) Math.round(height * scale));
        return new int[]{newWidth, newHeight};
    }

    public static int exifRotationDegrees(int exifOrientation) {
        switch (exifOrientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
            case ExifInterface.ORIENTATION_TRANSPOSE:
                return 90;
            case ExifInterface.ORIENTATION_ROTATE_180:
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                return 180;
            case ExifInterface.ORIENTATION_ROTATE_270:
            case ExifInterface.ORIENTATION_TRANSVERSE:
                return 270;
            default:
                return 0;
        }
    }

    public static boolean exifFlipHorizontal(int exifOrientation) {
        return exifOrientation == ExifInterface.ORIENTATION_FLIP_HORIZONTAL
            || exifOrientation == ExifInterface.ORIENTATION_FLIP_VERTICAL
            || exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE
            || exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE;
    }

    public static String sha256Hex(byte[] data) {
        if (data == null || data.length == 0) return "";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return LocalImageStorageProvider.toHex(digest.digest(data));
        } catch (NoSuchAlgorithmException error) {
            return "";
        }
    }

    private static final class CountingInputStream extends InputStream {
        private final InputStream delegate;
        private final long cap;
        private long total;

        CountingInputStream(InputStream delegate, long cap) {
            this.delegate = delegate;
            this.cap = cap;
        }

        long count() { return total; }

        void drainToLimit() throws IOException {
            byte[] buffer = new byte[8192];
            while (total < cap) {
                int read = delegate.read(buffer);
                if (read == -1) break;
                total += read;
            }
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value != -1) total++;
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = delegate.read(buffer, offset, length);
            if (read > 0) total += read;
            return read;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
