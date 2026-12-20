package com.example.grocergo.backend;

import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Public reference images are packaged with the release; private uploads use the authenticated
 * media API.
 */
final class CatalogAssets {
  private static final JSONObject SOURCES = loadSources();
  private static final Map<String, JSONObject> IMAGES = index();

  private CatalogAssets() {}

  private static JSONObject loadSources() {
    try (InputStream input =
        CatalogAssets.class.getResourceAsStream("/catalog/catalog_sources.json")) {
      if (input == null) throw new IOException("Catalog source manifest missing");
      return new JSONObject(
          new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
    } catch (IOException error) {
      throw new IllegalStateException(error);
    }
  }

  private static Map<String, JSONObject> index() {
    Map<String, JSONObject> result = new HashMap<>();
    for (String section : List.of("products", "shops")) {
      JSONArray entries = SOURCES.getJSONArray(section);
      for (int i = 0; i < entries.length(); i++) {
        JSONObject entry = entries.getJSONObject(i);
        result.put(entry.getString("asset"), entry);
      }
    }
    return Collections.unmodifiableMap(result);
  }

  static boolean serve(HttpExchange request, String path, String method) throws IOException {
    if (!path.equals("/v1/catalog") && !path.startsWith("/v1/catalog/images/")) return false;
    Server.require(method.equals("GET"), 405, "Chỉ hỗ trợ đọc danh mục tham khảo.");
    if (path.equals("/v1/catalog")) {
      Server.respond(request, 200, SOURCES);
      return true;
    }
    String file = path.substring("/v1/catalog/images/".length());
    JSONObject entry = IMAGES.get(file);
    Server.require(
        file.matches("catalog_[a-z0-9_]+\\.(jpg|png|webp)") && entry != null,
        404,
        "Không tìm thấy ảnh tham khảo.");
    try (InputStream input = CatalogAssets.class.getResourceAsStream("/catalog/images/" + file)) {
      Server.require(input != null, 404, "Ảnh tham khảo chưa được đóng gói.");
      byte[] bytes = input.readAllBytes();
      Server.require(
          Server.hashBytes(bytes).equals(entry.getString("sha256")),
          500,
          "Ảnh tham khảo không khớp dữ liệu nguồn.");
      request.getResponseHeaders().set("ETag", "\"" + entry.getString("sha256") + "\"");
      String mime =
          file.endsWith(".png")
              ? "image/png"
              : file.endsWith(".webp") ? "image/webp" : "image/jpeg";
      Server.send(request, 200, mime, bytes);
    }
    return true;
  }
}
