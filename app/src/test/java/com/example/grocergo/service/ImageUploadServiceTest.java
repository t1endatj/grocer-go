package com.example.grocergo.service;

import android.media.ExifInterface;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Kiểm thử đơn vị cho {@link LocalImageStorageProvider} và các quy tắc xử lý trong {@link ImageUploadService}.
 */
public class ImageUploadServiceTest {

    private File tempRoot;
    private LocalImageStorageProvider storage;
    private ImageUploadService service;

    @Before
    public void setUp() throws Exception {
        tempRoot = Files.createTempDirectory("grocergo-img-test").toFile();
        storage = new LocalImageStorageProvider(tempRoot);
        service = new ImageUploadService(null, storage, null);
    }

    @After
    public void tearDown() {
        deleteRecursively(tempRoot);
    }

    @Test
    public void storeMultipleRapidly_producesUniqueFilesWithoutOverwriting() throws Exception {
        Set<String> paths = new HashSet<>();
        byte[] sample = "fake-jpeg-payload".getBytes(StandardCharsets.UTF_8);

        for (int i = 0; i < 15; i++) {
            String path = storage.store(sample, ImageCategory.SCALE, "jpg");
            assertTrue("Mỗi lần lưu phải tạo đường dẫn duy nhất", paths.add(path));
            assertTrue("File vừa lưu phải tồn tại", storage.exists(path));
            assertTrue("File vừa lưu phải thuộc vùng quản lý", storage.isManaged(path));
        }
        assertEquals(15, paths.size());
    }

    @Test
    public void isManaged_rejectsExternalUrisAndOutsidePaths() throws Exception {
        File outside = Files.createTempFile("outside-img", ".jpg").toFile();
        try {
            assertFalse(storage.isManaged("content://media/external/images/media/42"));
            assertFalse(storage.isManaged("https://example.com/photo.jpg"));
            assertFalse(storage.isManaged(outside.getAbsolutePath()));
            assertFalse(storage.isManaged(tempRoot.getAbsolutePath() + File.separator + ".." + File.separator + outside.getName()));
            assertFalse(storage.delete(outside.getAbsolutePath()));
            assertTrue("Không được xóa file nằm ngoài thư mục quản lý", outside.exists());
        } finally {
            outside.delete();
        }
    }

    @Test
    public void deleteUnreferenced_removesOldOrphansAndKeepsActiveOrRecentFiles() throws Exception {
        byte[] bytesA = "photo-a".getBytes(StandardCharsets.UTF_8);
        byte[] bytesB = "photo-b".getBytes(StandardCharsets.UTF_8);
        byte[] bytesC = "photo-c".getBytes(StandardCharsets.UTF_8);

        String activePath = storage.store(bytesA, ImageCategory.SCALE, "jpg");
        String oldOrphanPath = storage.store(bytesB, ImageCategory.HANDOVER, "jpg");
        String freshOrphanPath = storage.store(bytesC, ImageCategory.COMPLAINT, "jpg");

        // Đặt thời gian sửa đổi cũ hơn ngưỡng 5 phút cho oldOrphanPath
        File oldFile = new File(oldOrphanPath);
        assertTrue(oldFile.setLastModified(System.currentTimeMillis() - 10 * 60 * 1000L));

        int deleted = service.cleanupUnreferenced(Collections.singleton(activePath), 5 * 60 * 1000L);
        assertEquals(1, deleted);
        assertTrue("Ảnh đang được đơn tham chiếu phải được giữ lại", storage.exists(activePath));
        assertFalse("Ảnh mồ côi đã quá tuổi phải bị xóa", storage.exists(oldOrphanPath));
        assertTrue("Ảnh mới tạo chưa quá minAgeMs phải được giữ lại để tránh race condition", storage.exists(freshOrphanPath));
    }

    @Test
    public void computeSha256_matchesIdenticalContentAndHandlesMissingFile() throws Exception {
        byte[] content = "identical-image-bytes".getBytes(StandardCharsets.UTF_8);
        String first = storage.store(content, ImageCategory.COMPLAINT, "jpg");
        String second = storage.store(content, ImageCategory.COMPLAINT, "jpg");

        String hash1 = storage.computeSha256(first);
        String hash2 = storage.computeSha256(second);
        assertFalse(hash1.isEmpty());
        assertEquals(hash1, hash2);
        assertEquals(ImageUploadService.sha256Hex(content), hash1);

        // Xóa file thủ công -> kiểm tra không crash (IMG11)
        assertTrue(storage.delete(first));
        assertFalse(storage.exists(first));
        assertEquals("", storage.computeSha256(first));
    }

    @Test
    public void isSupportedMimeType_acceptsValidImagesAndRejectsNonImages() {
        assertTrue(ImageUploadService.isSupportedMimeType("image/jpeg"));
        assertTrue(ImageUploadService.isSupportedMimeType("image/PNG"));
        assertTrue(ImageUploadService.isSupportedMimeType("image/webp"));
        assertTrue(ImageUploadService.isSupportedMimeType("image/heic"));
        assertTrue(ImageUploadService.isSupportedMimeType("image/heif"));

        assertFalse(ImageUploadService.isSupportedMimeType("application/pdf"));
        assertFalse(ImageUploadService.isSupportedMimeType("text/plain"));
        assertFalse(ImageUploadService.isSupportedMimeType("image/gif"));
        assertFalse(ImageUploadService.isSupportedMimeType("image/svg+xml"));
        assertFalse(ImageUploadService.isSupportedMimeType(""));
        assertFalse(ImageUploadService.isSupportedMimeType(null));
    }

    @Test
    public void calculateTargetDimensions_preservesAspectRatioAndNeverUpscales() {
        int[] landscape = ImageUploadService.calculateTargetDimensions(4000, 3000, 1280);
        assertArrayEquals(new int[]{1280, 960}, landscape);

        int[] portrait = ImageUploadService.calculateTargetDimensions(2000, 4000, 1280);
        assertArrayEquals(new int[]{640, 1280}, portrait);

        int[] small = ImageUploadService.calculateTargetDimensions(800, 600, 1280);
        assertArrayEquals(new int[]{800, 600}, small);

        int[] exact = ImageUploadService.calculateTargetDimensions(1280, 720, 1280);
        assertArrayEquals(new int[]{1280, 720}, exact);
    }

    @Test
    public void calculateInSampleSize_returnsPowerOfTwo() {
        assertEquals(1, ImageUploadService.calculateInSampleSize(1000, 800, 1280));
        assertEquals(2, ImageUploadService.calculateInSampleSize(3000, 2000, 1280));
        assertEquals(4, ImageUploadService.calculateInSampleSize(6000, 4000, 1280));
    }

    @Test
    public void exifHelpers_decodeRotationAndFlipCorrectly() {
        assertEquals(0, ImageUploadService.exifRotationDegrees(ExifInterface.ORIENTATION_NORMAL));
        assertEquals(90, ImageUploadService.exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_90));
        assertEquals(180, ImageUploadService.exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_180));
        assertEquals(270, ImageUploadService.exifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_270));

        assertFalse(ImageUploadService.exifFlipHorizontal(ExifInterface.ORIENTATION_ROTATE_90));
        assertTrue(ImageUploadService.exifFlipHorizontal(ExifInterface.ORIENTATION_FLIP_HORIZONTAL));
        assertTrue(ImageUploadService.exifFlipHorizontal(ExifInterface.ORIENTATION_TRANSPOSE));
    }

    @Test
    public void processAndStore_handlesNullUriSafelyWithoutCrashing() {
        ImageUploadService.UploadResult result = service.processAndStore(null, ImageCategory.SCALE, Collections.emptySet());
        assertFalse(result.success);
        assertEquals(ImageUploadService.ErrorCode.EMPTY_OR_UNREADABLE, result.errorCode);
        assertTrue(result.storedPath.isEmpty());

        ImageUploadService.BatchUploadResult batch = service.processAndStoreAll(
            Arrays.asList(null, null), ImageCategory.HANDOVER, 3, Collections.emptySet());
        assertFalse(batch.hasSaved());
        assertEquals(0, batch.savedPaths().size());
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        file.delete();
    }
}
