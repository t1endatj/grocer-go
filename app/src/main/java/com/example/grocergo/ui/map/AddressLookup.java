package com.example.grocergo.ui.map;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;
import com.example.grocergo.data.RemoteActions;
import com.example.grocergo.model.MarketData.GeoPoint;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Look up only after an explicit selection; never geocode while dragging a map. */
public final class AddressLookup {
  private static final ExecutorService IO = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  private AddressLookup() {}

  public static void reverse(Context context, GeoPoint point, Consumer<String> done) {
    Context app = context.getApplicationContext();
    IO.execute(
        () -> {
          String label = "";
          try {
            if (Geocoder.isPresent()) {
              List<Address> results =
                  new Geocoder(app, Locale.forLanguageTag("vi-VN"))
                      .getFromLocation(point.lat, point.lon, 1);
              if (results != null && !results.isEmpty()) label = results.get(0).getAddressLine(0);
            }
          } catch (Exception ignored) {
            /* Continue with the shared, rate-limited server fallback. */
          }
          if ((label == null || label.isEmpty()) && RemoteActions.enabled())
            try {
              label =
                  RemoteActions.request(
                          "GET",
                          "/v1/geocode?lat=" + point.lat + "&lon=" + point.lon,
                          null,
                          null,
                          null)
                      .optString("address");
            } catch (Exception ignored) {
              /* Manual entry remains available offline. */
            }
          String value = label == null ? "" : label;
          MAIN.post(() -> done.accept(value));
        });
  }

  public static void search(Context context, String query, Consumer<GeoPoint> done) {
    Context app = context.getApplicationContext();
    IO.execute(
        () -> {
          GeoPoint result = null;
          try {
            List<Address> places =
                new Geocoder(app, Locale.forLanguageTag("vi-VN")).getFromLocationName(query, 1);
            if (places != null && !places.isEmpty())
              result = new GeoPoint(places.get(0).getLatitude(), places.get(0).getLongitude());
          } catch (Exception ignored) {
          }
          GeoPoint point = result;
          MAIN.post(() -> done.accept(point));
        });
  }
}
