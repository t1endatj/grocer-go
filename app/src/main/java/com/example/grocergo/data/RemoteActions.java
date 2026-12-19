package com.example.grocergo.data;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import com.example.grocergo.BuildConfig;
import com.example.grocergo.MainActivity;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** All writes are commands confirmed by the server. A local snapshot is read-only cache. */
public final class RemoteActions {
  public static final String BASE = BuildConfig.API_BASE_URL;
  /** Chu kỳ HTTP polling đồng bộ trạng thái từ PostgreSQL REST API (thay cho snapshot listener). */
  public static final long POLL_INTERVAL_SECONDS = 4L;
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor();
  private static SharedPreferences online, local;
  private static volatile String token = "";
  private static volatile boolean configured, inFlight, resumed, polling;
  private static boolean scheduled;
  private static String connectionMessage = "";

  public static String connectionMessage() {
    return connectionMessage;
  }

  private static void connection(String message) {
    if (connectionMessage.equals(message)) return;
    connectionMessage = message;
    if (activity != null && !activity.isFinishing()) activity.onlineConnectionChanged();
  }

  private static MainActivity activity;
  private static ProgressDialog progress;
  private static JSONObject displayed = new JSONObject();
  private static final LinkedHashMap<String, JSONObject> drafts = new LinkedHashMap<>();
  private static final Runnable flush =
      () -> {
        if (!drafts.isEmpty()) send("draft.flush");
      };

  private RemoteActions() {}

  public static boolean enabled() {
    return configured;
  }

  public static void refresh() {
    MAIN.post(() -> connection("Đang tải dữ liệu…"));
    poll();
  }

  public static void prepare(MainActivity app, SharedPreferences cache) {
    online = app.getSharedPreferences("grocergo_server_v1", 0);
    local = cache;
    token = online.getString("token", "");
    configured = true;
    if (drafts.isEmpty())
      try {
        JSONObject saved = new JSONObject(online.getString("drafts", "{}"));
        Iterator<String> keys = saved.keys();
        while (keys.hasNext()) {
          String key = keys.next();
          drafts.put(key, saved.getJSONObject(key));
        }
      } catch (JSONException ignored) {
      }
    try {
      displayed = new JSONObject(online.getString("snapshot", "{}"));
    } catch (JSONException ignored) {
      displayed = new JSONObject();
    }
    if (token.isEmpty()) {
      SharedPreferences.Editor editor = local.edit();
      if (local.contains("java_demo_state") && !local.contains("pre_server_state_backup"))
        editor
            .putString("pre_server_state_backup", local.getString("java_demo_state", ""))
            .putString("pre_server_admin_backup", local.getString("grocergo_mobile_admin_v1", ""));
      editor.remove("java_demo_state").remove("grocergo_mobile_admin_v1").apply();
    } else copySnapshot(displayed);
  }

  public static void attach(MainActivity app) {
    activity = app;
    if (inFlight) busy(true);
    if (!scheduled) {
      scheduled = true;
      IO.scheduleWithFixedDelay(
          RemoteActions::poll, POLL_INTERVAL_SECONDS, POLL_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }
    if (!token.isEmpty() && !online.getString("pending", "").isEmpty() && !inFlight) {
      try {
        execute(new JSONObject(online.getString("pending", "")));
      } catch (JSONException ignored) {
        online.edit().remove("pending").apply();
      }
    }
    if (!drafts.isEmpty()) MAIN.postDelayed(flush, 900);
  }

  public static void resume(MainActivity app) {
    resumed = true;
  }

  public static void pause(MainActivity app) {
    if (activity == app) resumed = false;
  }

  public static void authorize(HttpURLConnection connection) {
    String value = token;
    if (!value.isEmpty() && connection.getURL().toString().startsWith(BASE + "/"))
      connection.setRequestProperty("Authorization", "Bearer " + value);
  }

  public static void lookup(String phone) {
    busy(true);
    IO.execute(
        () -> {
          try {
            JSONObject body = new JSONObject().put("phone", phone);
            JSONObject result =
                request(
                    "POST",
                    "/v1/account-exists",
                    body.toString().getBytes(StandardCharsets.UTF_8),
                    null,
                    null);
            MAIN.post(
                () -> {
                  busy(false);
                  if (activity != null && !activity.isFinishing())
                    activity.onlineOtpReady(phone, result.optBoolean("exists"));
                });
          } catch (Exception e) {
            MAIN.post(
                () -> {
                  busy(false);
                  error(e.getMessage());
                });
          }
        });
  }

  public static void authenticate(String phone, String otp, Bundle draft) {
    try {
      JSONObject body =
          new JSONObject().put("phone", phone).put("otp", otp).put("register", draft != null);
      if (draft != null) {
        DemoAccounts.Role role = DemoAccounts.Role.values()[draft.getInt("role")];
        String name = "", detail = "";
        if (role == DemoAccounts.Role.SELLER) {
          name = draft.getString("shop", "");
          detail =
              draft.getString("market", "")
                  + " · Sạp "
                  + draft.getString("booth", "")
                  + " · "
                  + new com.example.grocergo.model.MarketData.GeoPoint(
                          draft.getDouble("lat"), draft.getDouble("lon"))
                      .label();
        } else if (role == DemoAccounts.Role.DRIVER) {
          name = draft.getString("driver", "");
          detail = draft.getString("plate", "");
        }
        body.put("role", role.name()).put("name", name).put("detail", detail);
      }
      busy(true);
      IO.execute(
          () -> {
            try {
              JSONObject response =
                  request(
                      "POST",
                      "/v1/auth",
                      body.toString().getBytes(StandardCharsets.UTF_8),
                      null,
                      null);
              String value = response.getString("token");
              MAIN.post(
                  () -> {
                    token = value;
                    online.edit().putString("token", value).remove("pending").apply();
                    busy(false);
                    apply(response, "auth");
                  });
            } catch (Exception e) {
              MAIN.post(
                  () -> {
                    busy(false);
                    error(e.getMessage());
                  });
            }
          });
    } catch (JSONException e) {
      error("Thông tin đăng nhập không hợp lệ.");
    }
  }

  public static void logout() {
    String old = token;
    token = "";
    drafts.clear();
    MAIN.removeCallbacks(flush);
    online.edit().clear().apply();
    local.edit().remove("java_demo_state").remove("grocergo_mobile_admin_v1").apply();
    displayed = new JSONObject();
    IO.execute(
        () -> {
          try {
            request("POST", "/v1/logout", new byte[0], old, null);
          } catch (Exception ignored) {
          }
        });
    if (activity != null) activity.onlineApplied("logout", JSONObject.NULL);
  }

  public static void send(String op, Object... args) {
    if (token.isEmpty()) {
      error("Vui lòng đăng nhập trước khi tiếp tục.");
      return;
    }
    if (inFlight) {
      String waitingToken = token;
      MAIN.postDelayed(
          () -> {
            if (waitingToken.equals(token)) send(op, args);
          },
          150);
      return;
    }
    if (!online.getString("pending", "").isEmpty()) {
      retryDialog("Thao tác trước chưa được xác nhận. Vui lòng thử lại để kiểm tra kết quả.");
      return;
    }
    try {
      JSONArray values = new JSONArray();
      for (Object value : args) values.put(JSONObject.wrap(value));
      JSONObject body =
          new JSONObject()
              .put("op", op)
              .put("args", values)
              .put("requestId", UUID.randomUUID().toString())
              .put("adminVersion", displayed.optString("adminVersion"))
              .put("clientOp", op)
              .put("clientSilent", op.equals("draft.flush"));
      if (!drafts.isEmpty()) {
        JSONArray batch = new JSONArray();
        for (JSONObject change : drafts.values()) batch.put(change);
        if (!op.equals("draft.flush"))
          batch.put(new JSONObject().put("op", op).put("args", values));
        body.put("op", "batch").put("args", new JSONArray().put(batch));
        drafts.clear();
        online.edit().remove("drafts").apply();
      } else if (op.equals("draft.flush")) return;
      JSONObject state = displayed.optJSONObject("state");
      if (state != null) body.put("cartBase", state.optJSONArray("cart"));
      online.edit().putString("pending", body.toString()).commit();
      execute(body);
    } catch (JSONException e) {
      error("Không chuẩn bị được yêu cầu.");
    }
  }

  public static void draft(String op, Object... args) {
    try {
      JSONArray values = new JSONArray();
      for (Object value : args) values.put(JSONObject.wrap(value));
      String key = op + ":" + values.get(0);
      if (op.startsWith("update")) key += ":" + values.get(1) + ":" + values.get(2);
      drafts.put(key, new JSONObject().put("op", op).put("args", values));
      online.edit().putString("drafts", new JSONObject(drafts).toString()).apply();
      MAIN.removeCallbacks(flush);
      MAIN.postDelayed(flush, 900);
    } catch (JSONException e) {
      error("Không lưu được nội dung đang sửa.");
    }
  }

  public static void admin(JSONObject state) {
    send("admin.update", state);
  }

  private static void execute(JSONObject body) {
    boolean silent = body.optBoolean("clientSilent");
    if (silent) inFlight = true;
    else busy(true);
    String session = token;
    IO.execute(
        () -> {
          try {
            JSONObject response = null;
            IOException last = null;
            for (int attempt = 0; attempt < 2; attempt++) {
              try {
                response =
                    request(
                        "POST",
                        "/v1/commands",
                        body.toString().getBytes(StandardCharsets.UTF_8),
                        session,
                        null);
                break;
              } catch (ApiError e) {
                throw e;
              } catch (IOException e) {
                last = e;
              }
            }
            if (response == null) throw last;
            JSONObject finalResponse = response;
            MAIN.post(
                () -> {
                  if (!session.equals(token)) {
                    busy(false);
                    return;
                  }
                  online.edit().remove("pending").apply();
                  busy(false);
                  if (silent) {
                    DeliveryWindows.syncServerTime(finalResponse.optLong("serverTime"));
                    displayed = finalResponse;
                    online.edit().putString("snapshot", finalResponse.toString()).apply();
                    copySnapshot(finalResponse);
                  } else apply(finalResponse, body.optString("clientOp", body.optString("op")));
                });
          } catch (ApiError e) {
            JSONObject latest = null;
            try {
              latest = request("GET", "/v1/state", null, session, null);
            } catch (Exception ignored) {
            }
            JSONObject fresh = latest;
            MAIN.post(
                () -> {
                  if (!session.equals(token)) {
                    busy(false);
                    return;
                  }
                  online.edit().remove("pending").apply();
                  busy(false);
                  if (e.status == 401) {
                    logout();
                  } else if (fresh != null) apply(fresh, "rejected");
                  error(e.getMessage());
                });
          } catch (Exception e) {
            MAIN.post(
                () -> {
                  busy(false);
                  retryDialog(
                      "Chưa xác nhận được kết quả. Yêu cầu đã được giữ để thử lại, tránh thực hiện"
                          + " hai lần.");
                });
          }
        });
  }

  private static void poll() {
    MAIN.post(
        () -> {
          if (activity == null
              || activity.isFinishing()
              || !resumed
              || inFlight
              || polling
              || !drafts.isEmpty()
              || token.isEmpty()
              || !activity.onlineSafeToRefresh()
              || !online.getString("pending", "").isEmpty()) return;
          String session = token;
          polling = true;
          IO.execute(
              () -> {
                try {
                  JSONObject response = request("GET", "/v1/state", null, session, null);
                  MAIN.post(
                      () -> {
                        polling = false;
                        DeliveryWindows.syncServerTime(response.optLong("serverTime"));
                        if (session.equals(token)) connection("");
                        if (!inFlight
                            && session.equals(token)
                            && activity != null
                            && activity.onlineSafeToRefresh()) {
                          if (!same(displayed, response)) apply(response, "poll");
                        }
                      });
                } catch (ApiError e) {
                  MAIN.post(
                      () -> {
                        polling = false;
                        if (e.status == 401 && session.equals(token)) logout();
                        else connection("Không tải được dữ liệu. Kéo xuống để thử lại.");
                      });
                } catch (Exception e) {
                  MAIN.post(
                      () -> {
                        polling = false;
                        connection(
                            "Mất kết nối · Đang hiển thị dữ liệu đã lưu. Kéo xuống để thử lại.");
                      });
                }
              });
        });
  }

  private static boolean same(JSONObject a, JSONObject b) {
    return Objects.equals(String.valueOf(a.opt("state")), String.valueOf(b.opt("state")))
        && Objects.equals(String.valueOf(a.opt("admin")), String.valueOf(b.opt("admin")));
  }

  private static void apply(JSONObject response, String op) {
    DeliveryWindows.syncServerTime(response.optLong("serverTime"));
    displayed = response;
    online.edit().putString("snapshot", response.toString()).apply();
    copySnapshot(response);
    if (activity != null && !activity.isFinishing())
      activity.onlineApplied(op, response.opt("result"));
  }

  private static void copySnapshot(JSONObject snapshot) {
    JSONObject state = snapshot.optJSONObject("state"), admin = snapshot.optJSONObject("admin");
    if (state != null && admin != null)
      local
          .edit()
          .putString("java_demo_state", state.toString())
          .putString("grocergo_mobile_admin_v1", admin.toString())
          .apply();
  }

  private static void busy(boolean value) {
    inFlight = value;
    if (progress != null) {
      try {
        progress.dismiss();
      } catch (IllegalArgumentException ignored) {
      }
      progress = null;
    }
    if (value && activity != null && !activity.isFinishing()) {
      progress = new ProgressDialog(activity);
      progress.setMessage("Đang xử lý…");
      progress.setCancelable(false);
      progress.show();
    }
  }

  private static void retryDialog(String message) {
    if (activity == null || activity.isFinishing()) return;
    new AlertDialog.Builder(activity)
        .setTitle("Kết nối gián đoạn")
        .setMessage(message)
        .setPositiveButton(
            "Thử lại",
            (d, w) -> {
              if (!inFlight) {
                try {
                  String pending = online.getString("pending", "");
                  if (!pending.isEmpty()) execute(new JSONObject(pending));
                } catch (JSONException e) {
                  error("Không đọc được yêu cầu đang chờ.");
                }
              }
            })
        .setNegativeButton("Đóng", null)
        .show();
  }

  private static void error(String message) {
    if (activity != null && !activity.isFinishing())
      Toast.makeText(
              activity,
              message == null ? "Không thể kết nối tới ứng dụng." : message,
              Toast.LENGTH_LONG)
          .show();
  }

  static final class ApiError extends IOException {
    final int status;

    ApiError(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  public static JSONObject request(
      String method, String path, byte[] bytes, String session, String category)
      throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
    try {
      c.setConnectTimeout(12000);
      c.setReadTimeout(20000);
      c.setRequestMethod(method);
      c.setRequestProperty("Accept", "application/json");
      if (session != null && !session.isEmpty())
        c.setRequestProperty("Authorization", "Bearer " + session);
      if (category != null) c.setRequestProperty("X-Image-Category", category);
      if (bytes != null) {
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", category == null ? "application/json" : "image/jpeg");
        c.setFixedLengthStreamingMode(bytes.length);
        try (OutputStream out = c.getOutputStream()) {
          out.write(bytes);
        }
      }
      int status = c.getResponseCode();
      InputStream raw = status >= 400 ? c.getErrorStream() : c.getInputStream();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      if (raw != null)
        try (InputStream input = raw) {
          byte[] buffer = new byte[8192];
          int count;
          while ((count = input.read(buffer)) != -1) {
            if (out.size() + count > 4 * 1024 * 1024) throw new IOException("Phản hồi quá lớn.");
            out.write(buffer, 0, count);
          }
        }
      JSONObject result = new JSONObject(out.toString("UTF-8"));
      if (status >= 400)
        throw new ApiError(status, result.optString("error", "Yêu cầu chưa được xử lý."));
      return result;
    } catch (JSONException e) {
      throw new IOException("Server trả về dữ liệu không hợp lệ.", e);
    } finally {
      c.disconnect();
    }
  }

  public static String upload(byte[] bytes, String category) throws IOException {
    return request("POST", "/v1/media", bytes, token, category).optString("url");
  }
}
