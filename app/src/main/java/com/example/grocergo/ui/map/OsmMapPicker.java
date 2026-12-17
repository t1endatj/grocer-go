package com.example.grocergo.ui.map;

import static com.example.grocergo.model.MarketData.THAO_DIEN;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.net.http.HttpResponseCache;
import android.view.*;
import android.widget.*;
import com.example.grocergo.model.MarketData.GeoPoint;
import com.example.grocergo.ui.common.MarketViews;
import java.io.*;
import java.net.*;
import java.util.*;

/** A movable OSM map. Mercator projection also works outside the original demo areas. */
public final class OsmMapPicker {
  private static Runnable locationPermission;
  private static final int LOCATION_PERMISSION = 6440;

  private OsmMapPicker() {}

  public static void onPermissionResult(int request) {
    if (request != LOCATION_PERMISSION) return;
    Runnable pending = locationPermission;
    locationPermission = null;
    if (pending != null) pending.run();
  }

  public static void show(
      MarketViews ui,
      LinearLayout parent,
      GeoPoint initial,
      java.util.function.Consumer<GeoPoint> use) {
    show(ui, parent, initial, 0, 0, use);
  }

  public static void show(
      MarketViews ui,
      LinearLayout parent,
      GeoPoint initial,
      int fresh,
      int dry,
      java.util.function.Consumer<GeoPoint> use) {
    Context context = parent.getContext();
    Dialog dialog = new Dialog(context, android.R.style.Theme_Material_Light_NoActionBar);
    LinearLayout panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(16));
    panel.setBackgroundColor(0xfff6faf7);
    ui.title(panel, "Chọn vị trí");
    TextView hint = ui.note(panel, "Kéo bản đồ hoặc chạm để ghim. © OpenStreetMap contributors");
    MapCanvas map = new MapCanvas(context, initial == null ? THAO_DIEN : initial, fresh, dry);
    panel.addView(map, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout zoom = ui.row(panel, 4);
    ui.smallAction(zoom, "− Thu nhỏ", () -> map.zoom(-1));
    ui.smallAction(zoom, "+ Phóng to", () -> map.zoom(1));
    ui.smallAction(
        zoom,
        "Vị trí của tôi",
        () -> {
          if (!(context instanceof android.app.Activity)) return;
          android.app.Activity activity = (android.app.Activity) context;
          Runnable locate =
              () -> {
                if (!dialog.isShowing()) return;
                if (context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED
                    && context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                  hint.setText("Chưa cấp quyền vị trí. Bạn vẫn có thể ghim thủ công.");
                  return;
                }
                currentLocation(context, dialog, hint, map);
              };
          if (context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
              != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            locationPermission = locate;
            activity.requestPermissions(
                new String[] {
                  android.Manifest.permission.ACCESS_FINE_LOCATION,
                  android.Manifest.permission.ACCESS_COARSE_LOCATION
                },
                LOCATION_PERMISSION);
          } else locate.run();
        });
    EditText query = new EditText(context);
    query.setSingleLine(true);
    query.setHint("Tìm tên đường, địa điểm");
    panel.addView(query);
    ui.button(
        panel,
        "Tìm địa điểm",
        () -> {
          String text = query.getText().toString().trim();
          if (text.isEmpty()) return;
          hint.setText("Đang tìm địa điểm…");
          AddressLookup.search(
              context,
              text,
              point -> {
                if (!dialog.isShowing()) return;
                if (point == null) hint.setText("Chưa tìm được. Bạn vẫn có thể ghim trên bản đồ.");
                else {
                  map.setPoint(point);
                  hint.setText("Đã chọn địa điểm. Bấm Xem địa chỉ để xác nhận.");
                }
              });
        },
        true);
    ui.button(
        panel,
        "Xem địa chỉ đã ghim",
        () -> {
          GeoPoint selected = map.point;
          hint.setText("Đang tìm địa chỉ…");
          AddressLookup.reverse(
              context,
              selected,
              label -> {
                if (dialog.isShowing() && map.point == selected)
                  hint.setText(
                      label.isEmpty()
                          ? "Chưa tìm được địa chỉ. Bạn có thể nhập tay sau khi chọn."
                          : label);
              });
        },
        true);
    if (fresh > 0 || dry > 0)
      ui.note(panel, "Vòng xanh: đồ tươi " + fresh + " km · Vòng lam: đồ khô " + dry + " km");
    ui.note(panel, "© OpenStreetMap contributors · Dữ liệu bản đồ ODbL");
    LinearLayout actions = ui.row(panel, 0);
    ui.smallAction(actions, "Hủy", dialog::dismiss);
    ui.smallAction(
        actions,
        "Chọn vị trí",
        () -> {
          use.accept(map.point);
          dialog.dismiss();
        });
    dialog.setOnDismissListener(d -> locationPermission = null);
    dialog.setContentView(panel);
    dialog.show();
    dialog.getWindow().setLayout(-1, -1);
    panel.setOnApplyWindowInsetsListener(
        (v, insets) -> {
          panel.setPadding(
              ui.dp(16) + insets.getSystemWindowInsetLeft(),
              ui.dp(12) + insets.getSystemWindowInsetTop(),
              ui.dp(16) + insets.getSystemWindowInsetRight(),
              ui.dp(12) + insets.getSystemWindowInsetBottom());
          return insets;
        });
    map.reload();
  }

  @android.annotation.SuppressLint("MissingPermission")
  private static void currentLocation(
      Context context, Dialog dialog, TextView hint, MapCanvas map) {
    android.location.LocationManager locations =
        (android.location.LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
    String provider =
        locations.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
            ? android.location.LocationManager.NETWORK_PROVIDER
            : locations.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
                ? android.location.LocationManager.GPS_PROVIDER
                : null;
    if (provider == null) {
      hint.setText("Hãy bật vị trí trên thiết bị hoặc ghim thủ công.");
      return;
    }
    hint.setText("Đang lấy vị trí thiết bị…");
    final boolean[] finished = {false};
    android.location.LocationListener listener =
        new android.location.LocationListener() {
          @Override
          public void onLocationChanged(android.location.Location location) {
            finished[0] = true;
            locations.removeUpdates(this);
            if (!dialog.isShowing()) return;
            map.setPoint(new GeoPoint(location.getLatitude(), location.getLongitude()));
            hint.setText(
                "Đã ghim vị trí thiết bị · sai số khoảng "
                    + Math.round(location.getAccuracy())
                    + " m. Kiểm tra trước khi chọn.");
          }

          @Override
          public void onStatusChanged(String provider, int status, android.os.Bundle extras) {}

          @Override
          public void onProviderEnabled(String provider) {}

          @Override
          public void onProviderDisabled(String provider) {}
        };
    try {
      locations.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper());
      hint.postDelayed(
          () -> {
            locations.removeUpdates(listener);
            if (!finished[0] && dialog.isShowing())
              hint.setText("Chưa lấy được vị trí. Hãy thử lại hoặc ghim thủ công.");
          },
          10000);
    } catch (SecurityException | IllegalArgumentException error) {
      hint.setText("Không lấy được vị trí. Bạn có thể ghim thủ công.");
    }
  }

  private static final class MapCanvas extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, Bitmap> tiles = new HashMap<>();
    private int zoom = 13;
    private volatile int generation;
    private boolean loading;
    private GeoPoint point, center;
    private final int fresh, dry;
    private float downX, downY;

    MapCanvas(Context context, GeoPoint initial, int fresh, int dry) {
      super(context);
      point = center = initial;
      this.fresh = fresh;
      this.dry = dry;
      setMinimumHeight(220);
      setContentDescription("Bản đồ chọn vị trí");
      setFocusable(true);
    }

    double world() {
      return 256.0 * (1 << zoom);
    }

    double x(double lon) {
      return (lon + 180) / 360 * world();
    }

    double y(double lat) {
      double bounded = Math.max(-85, Math.min(85, lat));
      return (1 - Math.log(Math.tan(Math.PI / 4 + Math.toRadians(bounded) / 2)) / Math.PI)
          / 2
          * world();
    }

    GeoPoint from(double x, double y) {
      double w = world();
      return new GeoPoint(
          Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * y / w)))),
          ((x / w * 360 + 180) % 360 + 360) % 360 - 180);
    }

    void zoom(int delta) {
      zoom = Math.max(8, Math.min(18, zoom + delta));
      reload();
    }

    void setPoint(GeoPoint p) {
      point = center = p;
      reload();
    }

    void reload() {
      loading = true;
      int version = ++generation, z = zoom;
      double cx = x(center.lon), cy = y(center.lat);
      int radius = Math.max(2, (Math.max(getWidth(), getHeight()) / 256 + 1) / 2);
      File cacheDirectory = new File(getContext().getCacheDir(), "osm-http");
      new Thread(
              () -> {
                Map<String, Bitmap> loaded = new HashMap<>();
                try {
                  if (HttpResponseCache.getInstalled() == null)
                    HttpResponseCache.install(cacheDirectory, 16 * 1024 * 1024);
                } catch (IOException ignored) {
                }
                for (int col = (int) (cx / 256) - radius; col <= (int) (cx / 256) + radius; col++)
                  for (int row = (int) (cy / 256) - radius;
                      row <= (int) (cy / 256) + radius;
                      row++) {
                    if (version != generation) return;
                    if (row < 0 || row >= (1 << z)) continue;
                    int wrapped = (col % (1 << z) + (1 << z)) % (1 << z);
                    try {
                      HttpURLConnection c =
                          (HttpURLConnection)
                              new URL(
                                      "https://tile.openstreetmap.org/"
                                          + z
                                          + "/"
                                          + wrapped
                                          + "/"
                                          + row
                                          + ".png")
                                  .openConnection();
                      c.setRequestProperty(
                          "User-Agent",
                          "GrocerGo-Android/1.0 (+https://github.com/t1endatj/grocer-go)");
                      c.setConnectTimeout(3500);
                      c.setReadTimeout(3500);
                      try (InputStream input = c.getInputStream()) {
                        Bitmap b = BitmapFactory.decodeStream(input);
                        if (b != null) loaded.put(col + ":" + row, b);
                      } finally {
                        c.disconnect();
                      }
                    } catch (IOException ignored) {
                    }
                    Map<String, Bitmap> snapshot = new HashMap<>(loaded);
                    post(
                        () -> {
                          if (version == generation) {
                            tiles.clear();
                            tiles.putAll(snapshot);
                            invalidate();
                          }
                        });
                  }
                post(
                    () -> {
                      if (version == generation) {
                        loading = false;
                        invalidate();
                      }
                    });
              },
              "grocergo-map-tiles")
          .start();
      invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
      super.onSizeChanged(w, h, ow, oh);
      reload();
    }

    @Override
    protected void onDraw(Canvas canvas) {
      canvas.drawColor(0xffe2eae4);
      double left = x(center.lon) - getWidth() / 2.0, top = y(center.lat) - getHeight() / 2.0;
      for (Map.Entry<String, Bitmap> tile : tiles.entrySet()) {
        String[] xy = tile.getKey().split(":");
        canvas.drawBitmap(
            tile.getValue(),
            (float) (Integer.parseInt(xy[0]) * 256 - left),
            (float) (Integer.parseInt(xy[1]) * 256 - top),
            paint);
      }
      float px = (float) (x(point.lon) - left), py = (float) (y(point.lat) - top);
      double metersPerPixel = 156543.03392 * Math.cos(Math.toRadians(point.lat)) / (1 << zoom);
      for (int i = 0; i < 2; i++) {
        int km = i == 0 ? dry : fresh;
        if (km <= 0) continue;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        paint.setColor(i == 0 ? 0xff397fba : 0xff267247);
        canvas.drawCircle(px, py, (float) (km * 1000 / metersPerPixel), paint);
      }
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(Color.WHITE);
      canvas.drawCircle(px, py, 12, paint);
      paint.setColor(0xff185b3e);
      canvas.drawCircle(px, py, 8, paint);
      if (tiles.isEmpty()) {
        paint.setTextSize(18 * getResources().getDisplayMetrics().scaledDensity);
        paint.setColor(0xff294535);
        canvas.drawText(loading ? "Đang tải bản đồ…" : "Không tải được bản đồ", 12, 36, paint);
        canvas.drawText("Bạn vẫn có thể ghim thủ công", 12, 70, paint);
      }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getAction() == MotionEvent.ACTION_DOWN) {
        downX = e.getX();
        downY = e.getY();
        getParent().requestDisallowInterceptTouchEvent(true);
        return true;
      }
      if (e.getAction() == MotionEvent.ACTION_UP) {
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.hypot(dx, dy) < 16) {
          point =
              from(
                  x(center.lon) + e.getX() - getWidth() / 2.0,
                  y(center.lat) + e.getY() - getHeight() / 2.0);
          invalidate();
          performClick();
        } else {
          center = from(x(center.lon) - dx, y(center.lat) - dy);
          point = center;
          reload();
        }
        return true;
      }
      return true;
    }

    @Override
    public boolean performClick() {
      super.performClick();
      return true;
    }

    @Override
    protected void onDetachedFromWindow() {
      generation++;
      super.onDetachedFromWindow();
    }
  }
}
