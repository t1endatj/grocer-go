package com.example.grocergo.service;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Triển khai {@link ImageStorageProvider} tải ảnh trực tiếp lên Cloudinary qua HTTPS unsigned upload,
 * dùng thuần {@link HttpURLConnection} để không phụ thuộc thêm thư viện ngoài.
 *
 * <p>Khi nhóm cấu hình {@code cloudName} và {@code uploadPreset}, chỉ cần thay
 * {@code new LocalImageStorageProvider(this)} bằng {@code new CloudinaryImageStorageProvider(...)}
 * là toàn bộ ảnh cân (UC09), bàn giao (UC11) và khiếu nại (UC07) đồng bộ đa thiết bị.
 */
public final class CloudinaryImageStorageProvider implements ImageStorageProvider {
    private static final String DEFAULT_BASE_URL = "https://api.cloudinary.com/v1_1";
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 20_000;

    private final String cloudName;
    private final String uploadPreset;
    private final String baseFolder;
    private final String apiBaseUrl;

    public CloudinaryImageStorageProvider(String cloudName, String uploadPreset) {
        this(cloudName, uploadPreset, "grocergo", DEFAULT_BASE_URL);
    }

    public CloudinaryImageStorageProvider(String cloudName, String uploadPreset, String baseFolder, String apiBaseUrl) {
        if (cloudName == null || cloudName.trim().isEmpty()) {
            throw new IllegalArgumentException("cloudName must not be empty");
        }
        if (uploadPreset == null || uploadPreset.trim().isEmpty()) {
            throw new IllegalArgumentException("uploadPreset must not be empty");
        }
        this.cloudName = cloudName.trim();
        this.uploadPreset = uploadPreset.trim();
        this.baseFolder = baseFolder == null || baseFolder.trim().isEmpty() ? "grocergo" : baseFolder.trim();
        this.apiBaseUrl = apiBaseUrl == null || apiBaseUrl.trim().isEmpty() ? DEFAULT_BASE_URL : apiBaseUrl.trim();
    }

    @Override
    public String providerId() {
        return "cloudinary";
    }

    public String uploadEndpoint() {
        String cleanBase = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
        return cleanBase + "/" + cloudName + "/image/upload";
    }

    public String folderFor(ImageCategory category) {
        String sub = category == null ? "general" : category.folderName();
        return baseFolder + "/" + sub;
    }

    @Override
    public String store(byte[] imageBytes, ImageCategory category, String preferredExtension) throws IOException {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IOException("Empty image payload");
        }
        String ext = normalizeExtension(preferredExtension);
        String fileName = (category == null ? "img" : category.folderName()) + "_" + UUID.randomUUID() + "." + ext;
        String boundary = "----GrocerGoBoundary" + UUID.randomUUID().toString().replace("-", "");

        HttpURLConnection connection = (HttpURLConnection) new URL(uploadEndpoint()).openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

        try {
            try (DataOutputStream out = new DataOutputStream(connection.getOutputStream())) {
                writeFormField(out, boundary, "upload_preset", uploadPreset);
                writeFormField(out, boundary, "folder", folderFor(category));
                writeFileField(out, boundary, "file", fileName, "image/" + ("jpg".equals(ext) ? "jpeg" : ext), imageBytes);
                out.writeBytes("--" + boundary + "--\r\n");
                out.flush();
            }

            int status = connection.getResponseCode();
            String body = readStream(status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream());
            if (status < 200 || status >= 300) {
                throw new IOException("Cloudinary upload failed (HTTP " + status + "): " + body);
            }
            return parseSecureUrl(body);
        } finally {
            connection.disconnect();
        }
    }

    static String parseSecureUrl(String responseJson) throws IOException {
        try {
            JSONObject json = new JSONObject(responseJson);
            String secureUrl = json.optString("secure_url", "").trim();
            if (!secureUrl.isEmpty()) return secureUrl;
            String fallbackUrl = json.optString("url", "").trim();
            if (!fallbackUrl.isEmpty()) return fallbackUrl;
            throw new IOException("Cloudinary response missing secure_url");
        } catch (JSONException error) {
            throw new IOException("Invalid Cloudinary JSON response", error);
        }
    }

    @Override
    public boolean exists(String storedRef) {
        if (!isManaged(storedRef)) return false;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(storedRef.trim()).openConnection();
            connection.setRequestMethod("HEAD");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            int code = connection.getResponseCode();
            return code >= 200 && code < 300;
        } catch (IOException error) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    @Override
    public boolean isManaged(String storedRef) {
        if (storedRef == null) return false;
        String trimmed = storedRef.trim().toLowerCase(Locale.ROOT);
        return (trimmed.startsWith("https://res.cloudinary.com/" + cloudName.toLowerCase(Locale.ROOT) + "/")
            || trimmed.startsWith("http://res.cloudinary.com/" + cloudName.toLowerCase(Locale.ROOT) + "/"));
    }

    @Override
    public boolean delete(String storedRef) {
        // Unsigned client preset không xóa asset Cloudinary trực tiếp để tránh lộ API Secret trên app Android.
        return false;
    }

    @Override
    public int deleteUnreferenced(Set<String> activeRefs, long minAgeMs) {
        return 0;
    }

    @Override
    public String computeSha256(String storedRef) {
        if (!isManaged(storedRef)) return "";
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(storedRef.trim()).openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) return "";
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.toString();
        } catch (IOException | NoSuchAlgorithmException error) {
            return "";
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void writeFormField(DataOutputStream out, String boundary, String name, String value) throws IOException {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.writeBytes("\r\n");
    }

    private static void writeFileField(DataOutputStream out, String boundary, String fieldName, String fileName,
            String mimeType, byte[] bytes) throws IOException {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + fileName + "\"\r\n");
        out.writeBytes("Content-Type: " + mimeType + "\r\n\r\n");
        out.write(bytes);
        out.writeBytes("\r\n");
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int len;
            while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String normalizeExtension(String preferredExtension) {
        if (preferredExtension == null || preferredExtension.trim().isEmpty()) return "jpg";
        String clean = preferredExtension.trim().toLowerCase(Locale.ROOT).replace(".", "");
        return clean.isEmpty() ? "jpg" : clean;
    }
}
