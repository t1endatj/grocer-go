package com.example.grocergo.service;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lưu ảnh đã xử lý vào vùng lưu trữ nội bộ của ứng dụng ({@code filesDir/uploaded-images})
 * để không phụ thuộc quyền truy cập tạm thời của URI thư viện sau khi khởi động lại ứng dụng.
 */
public final class LocalImageStorageProvider implements ImageStorageProvider {
    public static final String DEFAULT_DIRECTORY = "uploaded-images";
    private static final String PROVIDER_ID = "local";
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final File rootDirectory;

    public LocalImageStorageProvider(Context context) {
        this(new File(context.getApplicationContext().getFilesDir(), DEFAULT_DIRECTORY));
    }

    public LocalImageStorageProvider(File rootDirectory) {
        if (rootDirectory == null) {
            throw new IllegalArgumentException("rootDirectory must not be null");
        }
        this.rootDirectory = rootDirectory;
    }

    public File rootDirectory() {
        return rootDirectory;
    }

    @Override
    public String providerId() {
        return PROVIDER_ID;
    }

    @Override
    public String store(byte[] imageBytes, ImageCategory category, String preferredExtension) throws IOException {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IOException("Empty image bytes");
        }
        ImageCategory targetCategory = category == null ? ImageCategory.SCALE : category;
        String extension = sanitizeExtension(preferredExtension);
        File categoryDir = new File(rootDirectory, targetCategory.folderName());
        if (!categoryDir.isDirectory() && !categoryDir.mkdirs()) {
            throw new IOException("Cannot create image directory: " + categoryDir.getAbsolutePath());
        }

        String uniqueName = targetCategory.folderName()
            + "_" + System.currentTimeMillis()
            + "_" + SEQUENCE.incrementAndGet()
            + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8)
            + "." + extension;

        File destination = new File(categoryDir, uniqueName);
        File tempFile = new File(categoryDir, uniqueName + ".tmp");

        boolean committed = false;
        try {
            try (FileOutputStream output = new FileOutputStream(tempFile)) {
                output.write(imageBytes);
                output.flush();
            }
            if (!tempFile.renameTo(destination)) {
                // Dự phòng trên một số hệ thống file nếu renameTo thất bại
                try (FileOutputStream output = new FileOutputStream(destination)) {
                    output.write(imageBytes);
                    output.flush();
                }
                tempFile.delete();
            }
            committed = true;
            return destination.getAbsolutePath();
        } finally {
            if (!committed) {
                tempFile.delete();
                destination.delete();
            }
        }
    }

    @Override
    public boolean exists(String storedRef) {
        File file = resolveManagedFile(storedRef);
        return file != null && file.isFile() && file.length() > 0;
    }

    @Override
    public boolean isManaged(String storedRef) {
        return resolveManagedFile(storedRef) != null;
    }

    @Override
    public boolean delete(String storedRef) {
        File file = resolveManagedFile(storedRef);
        return file != null && file.isFile() && file.delete();
    }

    @Override
    public int deleteUnreferenced(Set<String> activeRefs, long minAgeMs) {
        if (!rootDirectory.isDirectory()) return 0;
        Set<String> activeCanonicalPaths = new HashSet<>();
        if (activeRefs != null) {
            for (String ref : activeRefs) {
                File managed = resolveManagedFile(ref);
                if (managed != null) {
                    activeCanonicalPaths.add(canonicalPathOrEmpty(managed));
                }
            }
        }
        long cutoffMs = System.currentTimeMillis() - Math.max(0L, minAgeMs);
        return sweepDirectory(rootDirectory, activeCanonicalPaths, cutoffMs);
    }

    @Override
    public String computeSha256(String storedRef) {
        File file = resolveManagedFile(storedRef);
        if (file == null || !file.isFile() || file.length() == 0) return "";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            try (InputStream input = new FileInputStream(file)) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            return toHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException error) {
            return "";
        }
    }

    private int sweepDirectory(File dir, Set<String> activeCanonicalPaths, long cutoffMs) {
        File[] children = dir.listFiles();
        if (children == null) return 0;
        int deleted = 0;
        for (File child : children) {
            if (child.isDirectory()) {
                deleted += sweepDirectory(child, activeCanonicalPaths, cutoffMs);
                continue;
            }
            if (!child.isFile()) continue;
            if (child.lastModified() > cutoffMs) continue;
            String canonical = canonicalPathOrEmpty(child);
            if (!canonical.isEmpty() && !activeCanonicalPaths.contains(canonical)) {
                if (child.delete()) deleted++;
            }
        }
        return deleted;
    }

    // Bảo vệ chống path traversal và tránh đụng vào URI content:// hoặc file ngoài thư mục quản lý
    private File resolveManagedFile(String storedRef) {
        if (storedRef == null || storedRef.trim().isEmpty()) return null;
        String trimmed = storedRef.trim();
        if (trimmed.startsWith("content://") || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return null;
        }
        String path = trimmed.startsWith("file://") ? trimmed.substring("file://".length()) : trimmed;
        File candidate = new File(path);
        String rootCanonical = canonicalPathOrEmpty(rootDirectory);
        String candidateCanonical = canonicalPathOrEmpty(candidate);
        if (rootCanonical.isEmpty() || candidateCanonical.isEmpty()) return null;
        String prefix = rootCanonical.endsWith(File.separator) ? rootCanonical : rootCanonical + File.separator;
        if (!candidateCanonical.startsWith(prefix)) return null;
        return new File(candidateCanonical);
    }

    private static String canonicalPathOrEmpty(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException error) {
            return "";
        }
    }

    private static String sanitizeExtension(String extension) {
        if (extension == null) return "jpg";
        String cleaned = extension.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return cleaned.isEmpty() ? "jpg" : cleaned;
    }

    static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            hex.append(Character.forDigit((value >> 4) & 0xF, 16));
            hex.append(Character.forDigit(value & 0xF, 16));
        }
        return hex.toString();
    }
}
