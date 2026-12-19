package com.example.grocergo.backend;

import static com.example.grocergo.data.DemoAccounts.Role;

import android.content.SharedPreferences;
import com.example.grocergo.data.*;
import com.example.grocergo.model.MarketData.*;
import com.example.grocergo.service.ImageCategory;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** PostgreSQL transaction boundary around the same domain rules as the Android app. */
public final class Server {
  static final String STATE = "java_demo_state", ADMIN = "grocergo_mobile_admin_v1";
  static final Set<String> PERSONAL =
      Set.of(
          "address", "stock", "deliveryDay", "deliveryWindow", "cart", "addresses", "driverOnline");
  static final Set<String> FORBIDDEN_CLIENT_FIELDS =
      Set.of("deliveryFee", "commissionPercent", "totalAmount", "walletBalance");
  static final boolean DEMO_OTP_ENABLED =
      "true".equalsIgnoreCase(System.getenv().getOrDefault("DEMO_OTP_ENABLED", "false"));
  static final String BASE =
      System.getenv().getOrDefault("PUBLIC_URL", "https://grocer.caohoangphuc.id.vn");
  static final String DB =
      System.getenv().getOrDefault("DATABASE_URL", "jdbc:postgresql://127.0.0.1:5432/grocergo");
  static final String DBUSER = System.getenv().getOrDefault("DB_USER", "grocergo");
  static final SecureRandom RANDOM = new SecureRandom();
  static final ConcurrentHashMap<String, long[]> LIMITS = new ConcurrentHashMap<>();

  static final class Failure extends RuntimeException {
    final int status;

    Failure(int status, String message) {
      super(message);
      this.status = status;
    }
  }

  static void require(boolean value, int code, String message) {
    if (!value) throw new Failure(code, message);
  }

  static Connection connection() throws SQLException {
    return DriverManager.getConnection(DB, DBUSER, System.getenv("DB_PASSWORD"));
  }

  static String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  static String hashBytes(byte[] value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }

  static final class Prefs implements SharedPreferences {
    final Map<String, String> values = new HashMap<>();

    public String getString(String key, String fallback) {
      return values.getOrDefault(key, fallback);
    }

    public Editor edit() {
      return new Editor() {
        public Editor putString(String key, String value) {
          values.put(key, value);
          return this;
        }

        public void apply() {}
      };
    }
  }

  static final class Domain {
    final Connection db;
    final String phone;
    final Prefs prefs = new Prefs();
    final DemoStore store;
    final long revision;
    final java.util.function.LongSupplier clock;
    final Map<String, String> testMedia;

    Domain(Connection db, String phone) throws SQLException {
      this.db = db;
      this.phone = phone;
      this.clock = System::currentTimeMillis;
      this.testMedia = null;
      try (var q =
              db.prepareStatement(
                  "SELECT shared::text,admin::text,revision FROM domain_state WHERE id=1 FOR"
                      + " UPDATE");
          var r = q.executeQuery()) {
        r.next();
        JSONObject state = new JSONObject(r.getString(1));
        revision = r.getLong(3);
        if (!phone.isEmpty())
          try (var p =
              db.prepareStatement(
                  "SELECT personal::text FROM account_state WHERE phone=? FOR UPDATE")) {
            p.setString(1, phone);
            try (var a = p.executeQuery()) {
              if (a.next()) {
                JSONObject personal = new JSONObject(a.getString(1));
                for (String k : personal.keySet()) state.put(k, personal.get(k));
              }
            }
          }
        state.put("phone", phone);
        prefs.values.put(STATE, state.toString());
        prefs.values.put(ADMIN, r.getString(2));
      }
      store = new DemoStore(prefs);
      store.orders().removeDemoSeed();
    }

    // Constructor bộ nhớ dùng cho unit test ma trận phân quyền & mốc thời gian server (NEW-03)
    Domain(
        String sharedJson,
        String adminJson,
        String phone,
        java.util.function.LongSupplier clock,
        Map<String, String> testMedia) {
      this.db = null;
      this.phone = phone;
      this.revision = 1;
      this.clock = clock == null ? System::currentTimeMillis : clock;
      this.testMedia = testMedia;
      JSONObject state = new JSONObject(sharedJson);
      state.put("phone", phone);
      prefs.values.put(STATE, state.toString());
      prefs.values.put(ADMIN, adminJson);
      store = new DemoStore(prefs);
      store.orders().removeDemoSeed();
    }

    long nowMillis() {
      return clock.getAsLong();
    }

    void persist() throws SQLException {
      Map<String, String> imageHashes = new HashMap<>();
      try (var q =
              db.prepareStatement(
                  "SELECT id,sha256,CASE WHEN sha256 IS NULL THEN content END FROM media WHERE"
                      + " category='SCALE'");
          var r = q.executeQuery()) {
        while (r.next()) {
          String digest = r.getString(2);
          if (digest == null) {
            digest = hashBytes(r.getBytes(3));
            try (var update = db.prepareStatement("UPDATE media SET sha256=? WHERE id=?")) {
              update.setString(1, digest);
              update.setObject(2, r.getObject(1));
              update.executeUpdate();
            }
          }
          imageHashes.put(BASE + "/v1/media/" + r.getObject(1), digest);
        }
      }
      store.refreshOperationalAlerts(imageHashes);
      store.save();
      store.admin().save();
      JSONObject state = new JSONObject(prefs.getString(STATE, "{}"));
      JSONObject shared = new JSONObject(state.toString()), personal = new JSONObject();
      for (String k : PERSONAL) {
        if (state.has(k)) personal.put(k, state.get(k));
        shared.remove(k);
      }
      shared.remove("phone");
      // Default personal values remain in shared as a fallback for new accounts.
      try (var q = db.prepareStatement("SELECT shared::text FROM domain_state WHERE id=1");
          var r = q.executeQuery()) {
        r.next();
        JSONObject old = new JSONObject(r.getString(1));
        for (String k : PERSONAL) if (old.has(k)) shared.put(k, old.get(k));
      }
      try (var q =
          db.prepareStatement(
              "UPDATE domain_state SET"
                  + " shared=?::jsonb,admin=?::jsonb,revision=revision+1,updated_at=now() WHERE"
                  + " id=1")) {
        q.setString(1, shared.toString());
        q.setString(2, prefs.getString(ADMIN, "{}"));
        q.executeUpdate();
      }
      if (!phone.isEmpty())
        try (var q =
            db.prepareStatement("UPDATE account_state SET personal=?::jsonb WHERE phone=?")) {
          q.setString(1, personal.toString());
          q.setString(2, phone);
          q.executeUpdate();
        }
      try (var q =
          db.prepareStatement(
              "INSERT INTO order_records(number,customer_phone,stage,document) VALUES"
                  + " (?,?,?,?::jsonb) ON CONFLICT(number) DO UPDATE SET"
                  + " customer_phone=EXCLUDED.customer_phone,stage=EXCLUDED.stage,document=EXCLUDED.document")) {
        for (Order o : store.orders().history()) {
          q.setInt(1, o.number());
          q.setString(2, o.customerPhone);
          q.setString(3, o.stage().name());
          q.setString(4, DemoOrderJson.writeOrder(o).toString());
          q.addBatch();
        }
        q.executeBatch();
      }
    }

    boolean visible(Order o) {
      if (o.number() == 1000 && !o.walletCharged) return false;
      Role role = store.accounts().role();
      if (phone.isEmpty()) return !o.walletCharged;
      if (role == Role.ADMIN) return true;
      if (role == Role.CUSTOMER) return !o.walletCharged || phone.equals(o.customerPhone);
      if (store.accounts().awaitsApproval()) return false;
      if (role == Role.SELLER) {
        String name = shopName();
        return o.dispatchStarted && o.stops().stream().anyMatch(s -> s.shop.equals(name));
      }
      return store.orders().isCurrentDriver(o)
          || (o.allReady() && !o.isDelivered() && store.orders().isAvailableToDriver(o));
    }

    boolean canViewMedia(String ownerPhone, String ref) {
      if (phone.equals(ownerPhone) || store.publishedImage(ref)) return true;
      if (phone.isEmpty()) return false;
      Role role = store.accounts().role();
      if ((role == Role.SELLER || role == Role.DRIVER) && store.accounts().awaitsApproval())
        return false;
      for (Order o : store.orders().history()) {
        if (!visible(o)) continue;
        if (role == Role.ADMIN) {
          if (o.photos().allPhotoPaths().contains(ref)) return true;
        } else if (role == Role.CUSTOMER) {
          if (o.walletCharged
              && phone.equals(o.customerPhone)
              && o.photos().allPhotoPaths().contains(ref)) return true;
        } else if (role == Role.DRIVER) {
          if (store.orders().isCurrentDriver(o) && o.photos().handoverPhotos().contains(ref))
            return true;
          if (store.orders().isCurrentDriver(o) && o.photos().reviewPhotos(-1).contains(ref))
            return true;
          if (store.orders().isCurrentDriver(o)) {
            for (int i = 0; i < o.lineCount(); i++) {
              if (o.photos().scalePhotos(i).contains(ref)) return true;
            }
          }
        } else if (role == Role.SELLER) {
          String shop = shopName();
          for (int sIdx = 0; sIdx < o.stops().size(); sIdx++) {
            Stop s = o.stops().get(sIdx);
            if (!s.shop.equals(shop)) continue;
            if (o.photos().reviewPhotos(sIdx).contains(ref)) return true;
            for (int lineIndex : s.lineIndexes()) {
              if (o.photos().scalePhotos(lineIndex).contains(ref)) return true;
            }
          }
          if (o.complaintLine >= 0
              && o.complaintLine < o.lineCount()
              && shop.equals(o.assignedShop(o.complaintLine))
              && o.photos().complaintPhotos().contains(ref)) return true;
        }
      }
      return false;
    }

    String shopName() {
      return store.accounts().partnerName();
    }

    JSONObject snapshot(Object result) {
      store.save();
      store.admin().save();
      JSONObject state = new JSONObject(prefs.getString(STATE, "{}"));
      JSONArray orders = new JSONArray();
      Role currentRole = store.accounts().role();
      String currentShop = currentRole == Role.SELLER ? shopName() : "";
      for (Order o : store.orders().history()) {
        if (!visible(o)) continue;
        orders.put(
            currentRole == Role.SELLER
                ? redactOrderForSeller(o, currentShop)
                : DemoOrderJson.writeOrder(o));
      }
      // An empty order collection is valid. The Android domain supports it.
      state.put("orders", orders);
      for (String k :
          List.of("walletTopUps", "walletDeposits", "customerNames", "customerProfiles")) {
        JSONObject all = state.optJSONObject(k), own = new JSONObject();
        if (all != null && all.has(phone)) own.put(phone, all.get(phone));
        state.put(k, own);
      }
      state.put("customers", phone.isEmpty() ? new JSONArray() : new JSONArray().put(phone));
      // Return only the current driver's editable profile; the persisted global fallback belongs to
      // T01.
      state.put(
          "driverProfile",
          store.accounts().role() == Role.DRIVER
              ? new JSONArray(Arrays.asList(store.driverFullProfile()))
              : new JSONArray(List.of("", "", "", "")));
      JSONObject adminView = new JSONObject(prefs.getString(ADMIN, "{}"));
      JSONObject profiles = adminView.optJSONObject("profiles");
      if (profiles != null && store.accounts().role() != Role.ADMIN) {
        for (AdminStore.Partner partner : store.admin().partners)
          if (partner.driver && !phone.equals(store.admin().contactPhone(partner.id)))
            profiles.remove(partner.id);
      }
      if (store.accounts().role() != Role.ADMIN) {
        // Evidence and payment receipts belong to operational staff, not the public catalog.
        for (String key : List.of("alerts", "alertDetails", "alertRecords")) adminView.remove(key);
        JSONArray receipts = state.optJSONArray("payoutReceipts"), owned = new JSONArray();
        if (receipts != null && store.accounts().role() == Role.SELLER) {
          for (int i = 0; i < receipts.length(); i++) {
            JSONObject receipt = receipts.getJSONObject(i);
            if (shopName().equals(receipt.optString("shop"))) owned.put(receipt);
          }
        }
        state.put("payoutReceipts", owned);
      }
      return new JSONObject()
          .put("state", state)
          .put("admin", adminView)
          .put("adminVersion", hash(prefs.getString(ADMIN, "{}")))
          .put("revision", revision)
          .put("serverTime", nowMillis())
          .put("result", result == null ? JSONObject.NULL : result)
          .put("smsMode", DEMO_OTP_ENABLED ? "demo" : "disabled")
          .put(
              "wallet",
              store.accounts().role() == Role.CUSTOMER
                  ? new JSONObject()
                      .put("balance", store.wallet().balance())
                      .put("held", store.wallet().heldAmount())
                  : JSONObject.NULL);
    }

    Order order(JSONArray a) {
      Order o = store.orders().findExact(a.getInt(0));
      require(o != null && visible(o), 404, "Không tìm thấy đơn hàng.");
      return o;
    }

    void role(Role role) {
      require(
          !phone.isEmpty() && store.accounts().role() == role,
          403,
          "Bạn không có quyền thực hiện thao tác này.");
      if (role == Role.SELLER || role == Role.DRIVER)
        require(!store.accounts().awaitsApproval(), 403, "Hồ sơ chưa được duyệt.");
    }

    void customerOrder(Order o) {
      role(Role.CUSTOMER);
      require(
          o.walletCharged && phone.equals(o.customerPhone),
          403,
          "Đơn hàng không thuộc tài khoản này.");
    }

    void sellerStop(Order o, int stop) {
      role(Role.SELLER);
      require(
          stop >= 0 && stop < o.stops().size() && o.stops().get(stop).shop.equals(shopName()),
          403,
          "Gian hàng không sở hữu điểm lấy này.");
    }

    void line(Order o, int stop, int line) {
      sellerStop(o, stop);
      require(
          line >= 0 && line < o.lineCount() && o.stops().get(stop).lineIndexes().contains(line),
          400,
          "Dòng hàng không thuộc điểm lấy.");
    }

    static void rejectForbiddenFields(Object node) {
      if (node instanceof JSONObject obj) {
        for (String key : obj.keySet()) {
          require(
              !FORBIDDEN_CLIENT_FIELDS.contains(key),
              400,
              "Trường " + key + " không được phép chỉnh sửa từ client.");
          rejectForbiddenFields(obj.opt(key));
        }
      } else if (node instanceof JSONArray arr) {
        for (int i = 0; i < arr.length(); i++) {
          rejectForbiddenFields(arr.opt(i));
        }
      }
    }

    static JSONObject redactOrderForSeller(Order o, String shop) throws JSONException {
      JSONObject raw = DemoOrderJson.writeOrder(o);
      raw.put("customerPhone", "");
      raw.put("complainantPhone", "");
      raw.put(
          "address",
          new JSONObject()
              .put("name", "Khách hàng")
              .put("street", "Ẩn theo quyền riêng tư")
              .put("km", o.address.tenths));
      raw.put("deliveryPhoto", "");
      raw.put("handoverPhotos", new JSONArray());
      raw.put("driverRating", 0);
      raw.put("driverReview", "");
      raw.put("driverReviewPhotos", new JSONArray());
      JSONArray shopReviewPhotos = raw.optJSONArray("shopReviewPhotos");
      if (shopReviewPhotos != null) {
        List<Stop> allStops = o.stops();
        for (int s = 0; s < allStops.size() && s < shopReviewPhotos.length(); s++) {
          if (!shop.equals(allStops.get(s).shop)) shopReviewPhotos.put(s, new JSONArray());
        }
      }
      JSONObject points = raw.optJSONObject("shopPoints");
      if (points != null) {
        JSONObject ownPoints = new JSONObject();
        if (points.has(shop)) ownPoints.put(shop, points.get(shop));
        raw.put("shopPoints", ownPoints);
      }
      JSONArray lines = raw.optJSONArray("lines");
      JSONArray weights = raw.optJSONArray("weights");
      JSONArray actualPrices = raw.optJSONArray("actualPrices");
      JSONArray replacementPrices = raw.optJSONArray("replacementPrices");
      JSONArray proofs = raw.optJSONArray("proofs");
      JSONArray scalePhotos = raw.optJSONArray("scalePhotos");
      JSONArray scalePhotoGroups = raw.optJSONArray("scalePhotoGroups");
      for (int i = 0; i < o.lineCount(); i++) {
        if (shop.equals(o.assignedShop(i))) continue;
        if (lines != null && i < lines.length()) {
          JSONArray lineArr = lines.optJSONArray(i);
          if (lineArr != null && lineArr.length() > 3) lineArr.put(3, "");
        }
        if (weights != null && i < weights.length()) weights.put(i, 0);
        if (actualPrices != null && i < actualPrices.length()) actualPrices.put(i, 0);
        if (replacementPrices != null && i < replacementPrices.length()) replacementPrices.put(i, 0);
        if (proofs != null && i < proofs.length()) proofs.put(i, false);
        if (scalePhotos != null && i < scalePhotos.length()) scalePhotos.put(i, "");
        if (scalePhotoGroups != null && i < scalePhotoGroups.length())
          scalePhotoGroups.put(i, new JSONArray());
      }
      JSONArray ratings = raw.optJSONArray("ratings");
      JSONArray reviews = raw.optJSONArray("shopReviews");
      List<Stop> stops = o.stops();
      for (int s = 0; s < stops.size(); s++) {
        if (shop.equals(stops.get(s).shop)) continue;
        if (ratings != null && s < ratings.length()) ratings.put(s, 0);
        if (reviews != null && s < reviews.length()) reviews.put(s, "");
      }
      boolean ownComplaint =
          o.complaintLine >= 0
              && o.complaintLine < o.lineCount()
              && shop.equals(o.assignedShop(o.complaintLine));
      if (!ownComplaint) {
        raw.put("complaint", "");
        raw.put("complaintPhoto", false);
        raw.put("complaintPhotos", new JSONArray());
      }
      return raw;
    }

    Object command(String op, JSONArray a, JSONObject body) throws Exception {
      rejectForbiddenFields(body);
      rejectForbiddenFields(a);
      DemoOrders orders = store.orders();
      Order o;
      if (Set.of("selectCartLine", "setCartQuantity", "setCartNote", "removeCartLine")
          .contains(op)) {
        store.save();
        JSONArray current = new JSONObject(prefs.getString(STATE, "{}")).getJSONArray("cart");
        require(
            body.has("cartBase") && current.similar(body.getJSONArray("cartBase")),
            409,
            "Giỏ hàng đã thay đổi trên thiết bị khác. Vui lòng thử lại.");
      }
      switch (op) {
        case "batch":
          {
            JSONArray batch = a.getJSONArray(0);
            require(batch.length() > 0 && batch.length() <= 100, 400, "Quá nhiều thay đổi.");
            Object last = true;
            JSONObject sub = new JSONObject(body.toString());
            for (int i = 0; i < batch.length(); i++) {
              JSONObject item = batch.getJSONObject(i);
              String name = item.getString("op");
              require(!name.equals("batch"), 400, "Yêu cầu lồng nhau không hợp lệ.");
              last = command(name, item.getJSONArray("args"), sub);
              require(
                  !Boolean.FALSE.equals(last), 409, "Một thay đổi không hợp lệ. Vui lòng thử lại.");
              store.save();
              sub.put(
                  "cartBase", new JSONObject(prefs.getString(STATE, "{}")).optJSONArray("cart"));
            }
            return last;
          }
        case "add":
          role(Role.CUSTOMER);
          return store.add(a.getInt(0), positive(a.getInt(1), 100000), text(a.getString(2), 500));
        case "addAll":
          {
            role(Role.CUSTOMER);
            int count = 0;
            JSONArray lines = a.getJSONArray(0);
            require(lines.length() <= 100, 400, "Giỏ hàng quá lớn.");
            for (int i = 0; i < lines.length(); i++) {
              JSONArray l = lines.getJSONArray(i);
              if (store.add(l.getInt(0), positive(l.getInt(1), 100000), text(l.getString(2), 500)))
                count++;
            }
            return count;
          }
        case "selectCartLine":
          role(Role.CUSTOMER);
          store.selectCartLine(cart(a.getInt(0)), a.getBoolean(1));
          return true;
        case "selectAllCartLines":
          role(Role.CUSTOMER);
          store.selectAllCartLines(a.getBoolean(0));
          return true;
        case "setCartQuantity":
          role(Role.CUSTOMER);
          return store.setCartQuantity(cart(a.getInt(0)), positive(a.getInt(1), 100000));
        case "setCartNote":
          role(Role.CUSTOMER);
          store.setCartNote(cart(a.getInt(0)), text(a.getString(1), 500));
          return true;
        case "removeCartLine":
          role(Role.CUSTOMER);
          return store.removeCartLine(cart(a.getInt(0)));
        case "chooseDelivery":
          role(Role.CUSTOMER);
          store.chooseDelivery(a.getLong(0), text(a.getString(1), 100));
          return true;
        case "selectAddress":
          role(Role.CUSTOMER);
          require(
              a.getInt(0) >= 0 && a.getInt(0) < store.deliveryAddresses().size(),
              400,
              "Địa chỉ không tồn tại.");
          store.selectAddress(a.getInt(0));
          return true;
        case "selectStockOption":
          role(Role.CUSTOMER);
          require(a.getInt(0) >= 0 && a.getInt(0) < 2, 400, "Lựa chọn không hợp lệ.");
          store.selectStockOption(a.getInt(0));
          return true;
        case "saveDeliveryAddress":
          {
            role(Role.CUSTOMER);
            int i = a.getInt(0);
            require(i >= -1 && i < store.deliveryAddresses().size(), 400, "Địa chỉ không tồn tại.");
            double lat = a.getDouble(3), lon = a.getDouble(4);
            require(
                Double.isFinite(lat)
                    && Double.isFinite(lon)
                    && Math.abs(lat) <= 90
                    && Math.abs(lon) <= 180,
                400,
                "Tọa độ không hợp lệ.");
            store.saveDeliveryAddress(
                i, text(a.getString(1), 80), text(a.getString(2), 300), new GeoPoint(lat, lon));
            return true;
          }
        case "saveCustomerProfile":
          role(Role.CUSTOMER);
          return store.accounts().saveCustomerProfile(profileValues(a.getJSONArray(0), 5, this));
        case "saveCustomerName":
          role(Role.CUSTOMER);
          return store.accounts().saveCustomerName(text(a.getString(0), 48));
        case "topUp":
          role(Role.CUSTOMER);
          return store.wallet().topUp(a.getInt(0));
        case "placeOrder":
          {
            role(Role.CUSTOMER);
            long subtotal = 0;
            require(store.selectedCartLines().size() <= 100, 400, "Đơn hàng quá lớn.");
            for (Line item : store.selectedCartLines()) {
              require(item.price() > 0, 400, "Giá sản phẩm không hợp lệ.");
              subtotal += (long) item.price();
            }
            require(subtotal <= 20000000, 400, "Tổng giá trị đơn vượt giới hạn.");
            o = store.placeOrder(nowMillis());
            require(
                o != null, 409, "Không thể đặt đơn: kiểm tra giỏ hàng, số dư và khung giờ giao.");
            return o.number();
          }
        case "cancelOrder":
          o = order(a);
          customerOrder(o);
          return orders.cancelOrder(o);
        case "configureFish":
          role(Role.SELLER);
          return store.configureFish(a.getInt(0), a.getString(1), a.getJSONObject(2));
        case "setListingPhoto":
          role(Role.SELLER);
          verifyMedia(a.getString(1), ImageCategory.PRODUCT);
          return store.setListingPhoto(store.listing(a.getInt(0)), a.getString(1));
        case "saveListingFull":
          {
            role(Role.SELLER);
            int department = a.getInt(3);
            require(
                department >= 0 && department < Listing.DEPARTMENTS.length,
                400,
                "Danh mục không hợp lệ.");
            return store.saveListingFull(
                a.getInt(0),
                text(a.getString(1), 100),
                positive(a.getInt(2), 10000000),
                department,
                text(a.getString(4), 20),
                text(a.getString(5), 80),
                text(a.getString(6), 80),
                a.getString(7),
                a.getInt(8),
                a.getInt(9));
          }
        case "saveDailyListing":
          role(Role.SELLER);
          return store.saveDailyListing(
              store.listing(a.getInt(0)),
              a.getString(1),
              a.getInt(2),
              a.getBoolean(3),
              a.getInt(4),
              a.getInt(5));
        case "saveListingDetails":
          role(Role.SELLER);
          return store.saveListingDetails(
              store.listing(a.getInt(0)), text(a.getString(1), 80), text(a.getString(2), 80));
        case "saveListing":
          {
            role(Role.SELLER);
            int id = a.getInt(0);
            Listing listing = id < 0 ? null : store.listing(id);
            require(id < 0 || listing != null, 404, "Không tìm thấy sản phẩm.");
            int department = a.getInt(3);
            require(
                department >= 0 && department < Listing.DEPARTMENTS.length,
                400,
                "Danh mục không hợp lệ.");
            return store.saveListing(
                listing,
                text(a.getString(1), 100),
                positive(a.getInt(2), 10000000),
                department,
                text(a.getString(4), 20));
          }
        case "setListingAvailability":
          role(Role.SELLER);
          Listing l = store.listing(a.getInt(0));
          require(l != null, 404, "Không tìm thấy sản phẩm.");
          store.setListingAvailability(l, a.getBoolean(1));
          return true;
        case "saveSellerProfile":
          role(Role.SELLER);
          String[] profile =
              a.getJSONArray(0).length() == 2
                  ? strings(a.getJSONArray(0), 2)
                  : profileValues(a.getJSONArray(0), 9, this);
          if (profile.length == 9)
            require(
                !profile[0].isEmpty()
                    && !profile[1].isEmpty()
                    && !profile[2].isEmpty()
                    && DemoAccounts.validPhone(profile[3]),
                400,
                "Hồ sơ sạp chưa hợp lệ.");
          store.saveSellerProfile(profile);
          return true;
        case "saveDriverProfile":
          {
            role(Role.DRIVER);
            JSONArray input = a.getJSONArray(0);
            require(input.length() == 3 || input.length() == 4, 400, "Hồ sơ tài xế không hợp lệ.");
            String[] values = strings(input, input.length());
            for (int i = 0; i < 3; i++)
              require(!values[i].isEmpty(), 400, "Vui lòng điền đủ thông tin tài xế.");
            if (values.length == 3) {
              values = Arrays.copyOf(values, 4);
              values[3] = store.driverFullProfile()[3];
            }
            if (!values[3].isEmpty()) verifyMedia(values[3], ImageCategory.AVATAR);
            store.saveDriverProfile(values);
            return true;
          }
        case "acceptStop":
          o = order(a);
          sellerStop(o, a.getInt(1));
          require(
              o.stops().get(a.getInt(1)).state == StopState.PENDING, 409, "Đơn con đã được nhận.");
          orders.acceptStop(o, a.getInt(1));
          return true;
        case "fillSampleMeasurements":
          o = order(a);
          sellerStop(o, a.getInt(1));
          require(
              o.stops().get(a.getInt(1)).state == StopState.ACCEPTED,
              409,
              "Đơn con không còn cho phép sửa số cân.");
          orders.fillSampleMeasurements(o, a.getInt(1));
          return true;
        case "updateWeight":
          o = order(a);
          line(o, a.getInt(1), a.getInt(2));
          require(
              o.stops().get(a.getInt(1)).state == StopState.ACCEPTED,
              409,
              "Đơn con không còn cho phép sửa số cân.");
          require(a.getInt(3) >= 0 && a.getInt(3) <= 100000, 400, "Số cân không hợp lệ.");
          orders.updateWeight(o, a.getInt(1), a.getInt(2), a.getInt(3));
          return true;
        case "updateActualPrice":
          o = order(a);
          line(o, a.getInt(1), a.getInt(2));
          require(
              o.stops().get(a.getInt(1)).state == StopState.ACCEPTED,
              409,
              "Đơn con không còn cho phép sửa số cân.");
          require(a.getInt(3) >= 0 && a.getInt(3) <= 10000000, 400, "Giá không hợp lệ.");
          orders.updateActualPrice(o, a.getInt(1), a.getInt(2), a.getInt(3));
          return true;
        case "prepareStop":
          o = order(a);
          sellerStop(o, a.getInt(1));
          return orders.prepareStop(o, a.getInt(1));
        case "reportOutOfStock":
          {
            o = order(a);
            int stop = a.getInt(1), line = a.getInt(2);
            line(o, stop, line);
            require(
                o.dispatchStarted && o.canReportStock(stop, line),
                409,
                "Đơn con không còn cho phép báo hết hàng.");
            store.reportOutOfStock(o, stop, line);
            return true;
          }
        case "setDriverOnline":
          role(Role.DRIVER);
          store.setDriverOnline(a.getBoolean(0));
          return true;
        case "claimTrip":
          role(Role.DRIVER);
          require(store.driverOnline(), 409, "Bật Online trước khi nhận chuyến.");
          o = orders.findExact(a.getInt(0));
          require(o != null, 404, "Không tìm thấy chuyến.");
          return orders.claimTrip(o);
        case "pickupStop":
          role(Role.DRIVER);
          o = order(a);
          require(orders.isCurrentDriver(o), 403, "Bạn chưa nhận chuyến này.");
          require(
              a.getInt(1) >= 0 && a.getInt(1) < o.stops().size(), 400, "Điểm lấy không hợp lệ.");
          require(
              o.nextPickup() == a.getInt(1) && o.stops().get(a.getInt(1)).state == StopState.READY,
              409,
              "Chưa thể lấy hàng ở điểm này.");
          orders.pickupStop(o, a.getInt(1));
          return true;
        case "finishTrip":
          role(Role.DRIVER);
          o = order(a);
          require(orders.isCurrentDriver(o), 403, "Bạn chưa nhận chuyến này.");
          orders.finishTrip(o, nowMillis());
          return o.isDelivered();
        case "attachPhotos":
          {
            o = order(a);
            ImageCategory category = ImageCategory.valueOf(a.getString(1));
            int line = a.getInt(2);
            JSONArray refs = a.getJSONArray(3);
            boolean replace = a.getBoolean(4);
            boolean allowEmpty = category == ImageCategory.REVIEW && replace;
            require(
                (allowEmpty || refs.length() > 0) && refs.length() <= category.maxCount(),
                400,
                "Số ảnh không hợp lệ.");
            if (category == ImageCategory.SCALE) {
              int stop = -1;
              for (int i = 0; i < o.stops().size(); i++)
                if (o.stops().get(i).lineIndexes().contains(line)) stop = i;
              sellerStop(o, stop);
              require(
                  o.stops().get(stop).state == StopState.ACCEPTED && !o.isCancelledLine(line),
                  409,
                  "Đơn con không còn cho phép cập nhật ảnh cân.");
            } else if (category == ImageCategory.HANDOVER) {
              role(Role.DRIVER);
              require(orders.isCurrentDriver(o), 403, "Bạn chưa nhận chuyến này.");
            } else if (category == ImageCategory.REVIEW) {
              customerOrder(o);
              require(
                  o.isDelivered() && !o.isReviewed(),
                  409,
                  "Chỉ đính kèm ảnh đánh giá trước khi gửi đánh giá.");
            } else customerOrder(o);
            List<String> paths = new ArrayList<>();
            for (int i = 0; i < refs.length(); i++) {
              String path = refs.getString(i);
              verifyMedia(path, category);
              paths.add(path);
            }
            orders.attachPhotos(o, category, line, paths, a.getBoolean(4));
            return true;
          }
        case "submitComplaint":
          o = order(a);
          customerOrder(o);
          return orders.submitComplaint(
              o, a.getInt(1), text(a.getString(2), 1000), "", nowMillis());
        case "submitReview":
          {
            o = order(a);
            customerOrder(o);
            JSONArray scores = a.getJSONArray(1), comments = a.getJSONArray(2);
            require(
                scores.length() <= 4 && comments.length() == scores.length(),
                400,
                "Đánh giá không hợp lệ.");
            int[] s = new int[scores.length()];
            String[] c = new String[s.length];
            for (int i = 0; i < s.length; i++) {
              s[i] = scores.getInt(i);
              c[i] = text(comments.getString(i), 500);
            }
            return orders.submitReview(o, s, c);
          }
        case "resolveComplaint":
          role(Role.ADMIN);
          o = order(a);
          return orders.resolveComplaint(o, a.getInt(1), a.getBoolean(2));
        case "cancelOverdue":
          role(Role.ADMIN);
          return orders.cancelOverdue(order(a), nowMillis());
        case "recordPayout":
          role(Role.ADMIN);
          return orders.recordPayout(text(a.getString(0), 100));
        case "assignDriver":
          {
            role(Role.ADMIN);
            o = order(a);
            String id = a.getString(1);
            AdminStore.Partner p = store.admin().partner(id);
            require(
                p != null
                    && p.driver
                    && p.status == AdminStore.PartnerStatus.APPROVED
                    && !o.claimed
                    && !o.delivered,
                409,
                "Không thể gán tài xế.");
            o.dispatchDriverId = id;
            o.dispatchDriver = p.name;
            return true;
          }
        case "admin.update":
          {
            role(Role.ADMIN);
            store.admin().save();
            require(
                hash(prefs.getString(ADMIN, "{}")).equals(body.getString("adminVersion")),
                409,
                "Cấu hình đã thay đổi trên thiết bị khác. Vui lòng thử lại.");
            JSONObject admin = a.getJSONObject(0);
            validateAdmin(admin);
            prefs.values.put(ADMIN, admin.toString());
            return "reload-admin";
          }
        default:
          throw new Failure(400, "Thao tác không được hỗ trợ.");
      }
    }

    Line cart(int index) {
      require(
          index >= 0 && index < store.cartLines().size(),
          409,
          "Giỏ hàng đã thay đổi. Vui lòng thử lại.");
      return store.cartLines().get(index);
    }

    void verifyMedia(String path, ImageCategory category) throws Exception {
      require(path.startsWith(BASE + "/v1/media/"), 400, "Ảnh phải được tải lên server.");
      if (db == null) {
        String expected = phone + ":" + category.name();
        require(
            testMedia != null && expected.equals(testMedia.get(path)),
            403,
            "Bạn không sở hữu ảnh này.");
        return;
      }
      UUID id = UUID.fromString(path.substring((BASE + "/v1/media/").length()));
      try (var q =
          db.prepareStatement("SELECT 1 FROM media WHERE id=? AND owner_phone=? AND category=?")) {
        q.setObject(1, id);
        q.setString(2, phone);
        q.setString(3, category.name());
        try (var r = q.executeQuery()) {
          require(r.next(), 403, "Bạn không sở hữu ảnh này.");
        }
      }
    }
  }

  static int positive(int n, int max) {
    require(n > 0 && n <= max, 400, "Giá trị nằm ngoài giới hạn.");
    return n;
  }

  static String text(String s, int max) {
    require(s.length() <= max, 400, "Nội dung quá dài.");
    return s.trim();
  }

  static String[] profileValues(JSONArray a, int n, Domain domain) throws Exception {
    require(a.length() == n, 400, "Hồ sơ không hợp lệ.");
    String[] values = new String[n];
    for (int i = 0; i < n; i++) values[i] = text(a.getString(i), i == 5 ? 500 : 300);
    int avatar = n == 5 ? 4 : 7;
    if (!values[avatar].isEmpty()) domain.verifyMedia(values[avatar], ImageCategory.AVATAR);
    if (n == 9 && !values[8].isEmpty()) domain.verifyMedia(values[8], ImageCategory.COVER);
    return values;
  }

  static String[] strings(JSONArray a, int n) {
    require(a.length() == n, 400, "Hồ sơ không hợp lệ.");
    String[] result = new String[n];
    for (int i = 0; i < n; i++) result[i] = text(a.getString(i), 100);
    return result;
  }

  static void validateAdmin(JSONObject a) {
    JSONObject fees = a.getJSONObject("fees");
    for (String k : List.of("base", "included", "km", "stop", "commission"))
      require(fees.getInt(k) >= 0 && fees.getInt(k) <= 1000000, 400, "Phí không hợp lệ.");
    require(fees.getInt("commission") <= 100, 400, "Hoa hồng không hợp lệ.");
    JSONArray areas = a.getJSONArray("areas");
    require(areas.length() > 0 && areas.length() <= 30, 400, "Khu vực không hợp lệ.");
    for (int i = 0; i < areas.length(); i++) {
      JSONObject p = areas.getJSONObject(i);
      positive(p.getInt("fresh"), 100);
      positive(p.getInt("dry"), 200);
      for (String k : List.of("cutoff", "start", "end"))
        require(p.getString(k).matches("([01][0-9]|2[0-3]):[0-5][0-9]"), 400, "Giờ không hợp lệ.");
    }
    require(
        a.getInt("normal") >= 0 && a.getInt("normal") <= 100 && a.getInt("high") == 25,
        400,
        "Ngưỡng cảnh báo không hợp lệ.");
    require(
        a.getInt("rotation") >= 0 && a.getInt("rotation") <= 100,
        400,
        "Tỉ lệ xoay vòng không hợp lệ.");
    positive(a.getInt("gap"), 200);
    for (int i = 0; i < areas.length(); i++) {
      JSONObject area = areas.getJSONObject(i);
      require(!area.getString("name").trim().isEmpty(), 400, "Tên khu vực không được trống.");
      require(
          area.getString("cutoff").compareTo(area.getString("start")) < 0
              && area.getString("start").compareTo(area.getString("end")) < 0,
          400,
          "Giờ chốt phải trước giờ giao, giờ kết thúc phải sau giờ bắt đầu.");
      require(
          area.has("lat")
              && area.has("lon")
              && Double.isFinite(area.getDouble("lat"))
              && Double.isFinite(area.getDouble("lon"))
              && Math.abs(area.getDouble("lat")) <= 90
              && Math.abs(area.getDouble("lon")) <= 180,
          400,
          "Vị trí khu vực không hợp lệ.");
    }
    JSONObject states = a.getJSONObject("partners");
    for (String id : states.keySet())
      require(states.getInt(id) >= 0 && states.getInt(id) <= 2, 400, "Trạng thái không hợp lệ.");
  }

  static void initialize() throws Exception {
    try (Connection c = connection()) {
      c.setAutoCommit(false);
      c.createStatement().execute("SELECT pg_advisory_xact_lock(74129001)");
      c.createStatement()
          .execute(
              "CREATE TABLE IF NOT EXISTS schema_migrations(name text PRIMARY KEY,applied_at"
                  + " timestamptz NOT NULL DEFAULT now())");
      Path schema =
          Path.of(
              System.getenv().getOrDefault("SCHEMA_FILE", "backend/migrations/001_initial.sql"));
      try (var files = Files.list(schema.getParent())) {
        for (Path migration :
            files
                .filter(path -> path.getFileName().toString().matches("[0-9]+_.*\\.sql"))
                .sorted()
                .toList()) {
          String name = migration.getFileName().toString();
          boolean applied;
          try (var q = c.prepareStatement("SELECT 1 FROM schema_migrations WHERE name=?")) {
            q.setString(1, name);
            try (var r = q.executeQuery()) {
              applied = r.next();
            }
          }
          if (!applied) {
            c.createStatement().execute(Files.readString(migration));
            try (var q = c.prepareStatement("INSERT INTO schema_migrations(name) VALUES(?)")) {
              q.setString(1, name);
              q.executeUpdate();
            }
          }
        }
      }
      c.createStatement()
          .execute(
              "CREATE TABLE IF NOT EXISTS order_records(number integer PRIMARY KEY,customer_phone"
                  + " text NOT NULL,stage text NOT NULL,document jsonb NOT NULL); CREATE TABLE IF"
                  + " NOT EXISTS audit_events(id bigserial PRIMARY KEY,phone text NOT"
                  + " NULL,operation text NOT NULL,created_at timestamptz NOT NULL DEFAULT"
                  + " now());");
      Prefs p = new Prefs();
      DemoStore seed = new DemoStore(p);
      seed.save();
      seed.admin().save();
      try (var q =
          c.prepareStatement(
              "INSERT INTO domain_state(id,shared,admin) VALUES(1,?::jsonb,?::jsonb) ON CONFLICT DO"
                  + " NOTHING")) {
        q.setString(1, p.getString(STATE, "{}"));
        q.setString(2, p.getString(ADMIN, "{}"));
        q.executeUpdate();
      }
      c.commit();
    }
  }

  static String authenticate(HttpExchange x, Connection db) throws Exception {
    String auth = x.getRequestHeaders().getFirst("Authorization");
    require(auth != null && auth.startsWith("Bearer "), 401, "Vui lòng đăng nhập.");
    try (var q =
        db.prepareStatement(
            "SELECT phone FROM api_sessions WHERE token_hash=? AND expires_at>now()")) {
      q.setString(1, hash(auth.substring(7)));
      try (var r = q.executeQuery()) {
        require(r.next(), 401, "Phiên đăng nhập đã hết hạn.");
        return r.getString(1);
      }
    }
  }

  static void limit(HttpExchange x, String kind, int max) {
    String ip = x.getRequestHeaders().getFirst("CF-Connecting-IP");
    if (ip == null) ip = x.getRemoteAddress().getAddress().getHostAddress();
    long now = System.currentTimeMillis();
    if (LIMITS.size() > 10000) LIMITS.entrySet().removeIf(e -> now - e.getValue()[0] > 300000);
    long[] item = LIMITS.computeIfAbsent(kind + ip, k -> new long[] {now, 0});
    synchronized (item) {
      if (now - item[0] > 60000) {
        item[0] = now;
        item[1] = 0;
      }
      require(++item[1] <= max, 429, "Quá nhiều yêu cầu. Vui lòng thử lại sau.");
    }
  }

  static byte[] read(HttpExchange x, int max) throws IOException {
    byte[] b = x.getRequestBody().readNBytes(max + 1);
    require(b.length <= max, 413, "Dữ liệu quá lớn.");
    return b;
  }

  static JSONObject json(HttpExchange x) throws IOException {
    return new JSONObject(new String(read(x, 256 * 1024), StandardCharsets.UTF_8));
  }

  static void respond(HttpExchange x, int status, JSONObject body) throws IOException {
    send(
        x,
        status,
        "application/json; charset=utf-8",
        body.toString().getBytes(StandardCharsets.UTF_8));
  }

  static void send(HttpExchange x, int status, String mime, byte[] bytes) throws IOException {
    x.getResponseHeaders().set("Content-Type", mime);
    x.getResponseHeaders().set("Cache-Control", "no-store");
    x.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
    x.sendResponseHeaders(status, bytes.length);
    x.getResponseBody().write(bytes);
  }

  // One fallback request at a time across all app clients, with shared caching.
  static final Map<String, String> GEOCODE_CACHE = new ConcurrentHashMap<>();
  static long lastGeocode;

  static synchronized String reverseAddress(double lat, double lon) throws Exception {
    String key = String.format(Locale.ROOT, "%.5f,%.5f", lat, lon);
    if (GEOCODE_CACHE.containsKey(key)) return GEOCODE_CACHE.get(key);
    long delay = 1100 - (System.currentTimeMillis() - lastGeocode);
    if (delay > 0) Thread.sleep(delay);
    lastGeocode = System.currentTimeMillis();
    String host =
        System.getenv().getOrDefault("NOMINATIM_URL", "https://nominatim.openstreetmap.org");
    HttpURLConnection request =
        (HttpURLConnection)
            new URL(
                    host
                        + "/reverse?format=jsonv2&lat="
                        + lat
                        + "&lon="
                        + lon
                        + "&accept-language=vi")
                .openConnection();
    request.setRequestProperty(
        "User-Agent", "GrocerGo/1.0 (+https://github.com/t1endatj/grocer-go)");
    request.setConnectTimeout(5000);
    request.setReadTimeout(5000);
    try (InputStream input = request.getInputStream()) {
      String value =
          new JSONObject(new String(input.readNBytes(65536), StandardCharsets.UTF_8))
              .optString("display_name");
      if (GEOCODE_CACHE.size() > 2000) GEOCODE_CACHE.clear();
      GEOCODE_CACHE.put(key, value);
      return value;
    } finally {
      request.disconnect();
    }
  }

  static void handle(HttpExchange x) {
    try {
      String path = x.getRequestURI().getPath(), method = x.getRequestMethod();
      limit(x, "api", 240);
      if (path.equals("/health") && method.equals("GET")) {
        try (Connection c = connection()) {
          c.createStatement().execute("SELECT 1");
          respond(
              x,
              200,
              new JSONObject()
                  .put("status", "ok")
                  .put("database", "postgresql")
                  .put("smsMode", DEMO_OTP_ENABLED ? "demo" : "disabled"));
        }
        return;
      }
      if (path.equals("/") && method.equals("GET")) {
        respond(
            x,
            200,
            new JSONObject()
                .put("app", "GrocerGo API")
                .put("smsMode", DEMO_OTP_ENABLED ? "demo" : "disabled")
                .put("health", "/health"));
        return;
      }
      if (CatalogAssets.serve(x, path, method)) return;
      if (path.equals("/v1/geocode") && method.equals("GET")) {
        limit(x, "geocode", 10);
        Map<String, String> params = new HashMap<>();
        String query = x.getRequestURI().getRawQuery();
        if (query != null)
          for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts.length == 2) params.put(parts[0], parts[1]);
          }
        double lat = Double.parseDouble(params.getOrDefault("lat", "NaN")),
            lon = Double.parseDouble(params.getOrDefault("lon", "NaN"));
        require(
            Double.isFinite(lat)
                && Double.isFinite(lon)
                && Math.abs(lat) <= 90
                && Math.abs(lon) <= 180,
            400,
            "Tọa độ không hợp lệ.");
        respond(x, 200, new JSONObject().put("address", reverseAddress(lat, lon)));
        return;
      }
      try (Connection c = connection()) {
        c.setAutoCommit(false);
        c.createStatement()
            .execute("SET LOCAL lock_timeout='10s'; SET LOCAL statement_timeout='15s'");
        if (path.equals("/v1/account-exists") && method.equals("POST")) {
          limit(x, "auth", 30);
          String phone = json(x).getString("phone");
          require(DemoAccounts.validPhone(phone), 400, "Số điện thoại không hợp lệ.");
          Domain d = new Domain(c, "");
          boolean exists = d.store.accounts().hasAccount(phone);
          c.commit();
          respond(x, 200, new JSONObject().put("exists", exists));
          return;
        }
        if (path.equals("/v1/auth") && method.equals("POST")) {
          limit(x, "auth", 30);
          JSONObject body = json(x);
          String phone = body.getString("phone"), otp = body.getString("otp");
          require(DEMO_OTP_ENABLED, 401, "Chế độ OTP demo đang tắt.");
          require(
              DemoAccounts.validPhone(phone) && DemoAccounts.SAMPLE_OTP.equals(otp),
              401,
              "Số điện thoại hoặc OTP demo không đúng.");
          Domain d = new Domain(c, phone);
          boolean register = body.optBoolean("register");
          boolean ok;
          if (register) {
            Role role = Role.valueOf(body.getString("role"));
            require(role != Role.ADMIN, 403, "Không thể tự đăng ký quản trị viên.");
            String name = text(body.optString("name"), 100),
                detail = text(body.optString("detail"), 300);
            require(
                role == Role.CUSTOMER || (!name.isEmpty() && !detail.isEmpty()),
                400,
                "Vui lòng nhập đầy đủ hồ sơ đối tác.");
            ok = d.store.accounts().register(phone, otp, role, name, detail);
          } else ok = d.store.accounts().login(phone, otp);
          require(
              ok,
              409,
              register
                  ? "Số điện thoại đã được đăng ký."
                  : "Tài khoản chưa tồn tại. Vui lòng đăng ký.");
          try (var q =
              c.prepareStatement(
                  "INSERT INTO account_state(phone) VALUES(?) ON CONFLICT DO NOTHING")) {
            q.setString(1, phone);
            q.executeUpdate();
          }
          byte[] random = new byte[32];
          RANDOM.nextBytes(random);
          String token = HexFormat.of().formatHex(random);
          try (var q =
              c.prepareStatement("INSERT INTO api_sessions(token_hash,phone) VALUES(?,?)")) {
            q.setString(1, hash(token));
            q.setString(2, phone);
            q.executeUpdate();
          }
          d.persist();
          JSONObject response = d.snapshot(true).put("token", token);
          c.commit();
          respond(x, 200, response);
          return;
        }
        String phone = authenticate(x, c);
        Domain d = new Domain(c, phone);
        d.store.orders().dispatchDue(System.currentTimeMillis());
        if (path.equals("/v1/state") && method.equals("GET")) {
          d.persist();
          JSONObject response = d.snapshot(null);
          c.commit();
          respond(x, 200, response);
          return;
        }
        if (path.equals("/v1/logout") && method.equals("POST")) {
          try (var q = c.prepareStatement("DELETE FROM api_sessions WHERE token_hash=?")) {
            q.setString(1, hash(x.getRequestHeaders().getFirst("Authorization").substring(7)));
            q.executeUpdate();
          }
          c.commit();
          respond(x, 200, new JSONObject().put("ok", true));
          return;
        }
        if (path.equals("/v1/commands") && method.equals("POST")) {
          JSONObject body = json(x);
          String op = body.getString("op"), requestHash = hash(body.toString());
          UUID id = UUID.fromString(body.getString("requestId"));
          Object result = null;
          boolean duplicate = false;
          try (var q =
              c.prepareStatement(
                  "SELECT request_hash,result::text FROM command_receipts WHERE phone=? AND"
                      + " request_id=?")) {
            q.setString(1, phone);
            q.setObject(2, id);
            try (var r = q.executeQuery()) {
              if (r.next()) {
                require(
                    r.getString(1).equals(requestHash),
                    409,
                    "Mã yêu cầu đã được dùng cho thao tác khác.");
                result = new JSONObject(r.getString(2)).opt("value");
                duplicate = true;
              }
            }
          }
          if (!duplicate) {
            result = d.command(op, body.getJSONArray("args"), body);
            require(
                !Boolean.FALSE.equals(result),
                409,
                "Thao tác không hợp lệ với trạng thái hiện tại. Dữ liệu đã được tải lại.");
            if ("reload-admin".equals(result)) {
              try (var q =
                  c.prepareStatement("UPDATE domain_state SET admin=?::jsonb WHERE id=1")) {
                q.setString(1, d.prefs.getString(ADMIN, "{}"));
                q.executeUpdate();
              }
              d = new Domain(c, phone);
              result = true;
            }
            d.persist();
            try (var q =
                c.prepareStatement(
                    "INSERT INTO command_receipts(phone,request_id,request_hash,result)"
                        + " VALUES(?,?,?,?::jsonb)")) {
              q.setString(1, phone);
              q.setObject(2, id);
              q.setString(3, requestHash);
              q.setString(4, new JSONObject().put("value", result).toString());
              q.executeUpdate();
            }
            try (var q =
                c.prepareStatement("INSERT INTO audit_events(phone,operation) VALUES(?,?)")) {
              q.setString(1, phone);
              q.setString(2, op);
              q.executeUpdate();
            }
          }
          JSONObject response = d.snapshot(result);
          c.commit();
          respond(x, 200, response);
          return;
        }
        if (path.equals("/v1/media") && method.equals("POST")) {
          limit(x, "upload", 30);
          ImageCategory cat =
              ImageCategory.valueOf(x.getRequestHeaders().getFirst("X-Image-Category"));
          if (cat == ImageCategory.SCALE) d.role(Role.SELLER);
          else if (cat == ImageCategory.HANDOVER) d.role(Role.DRIVER);
          else if (cat == ImageCategory.PRODUCT || cat == ImageCategory.COVER) d.role(Role.SELLER);
          else if (cat != ImageCategory.AVATAR) d.role(Role.CUSTOMER);
          try (var quota =
              c.prepareStatement(
                  "SELECT count(*),coalesce(sum(octet_length(content)),0) FROM media WHERE"
                      + " owner_phone=?")) {
            quota.setString(1, phone);
            try (var r = quota.executeQuery()) {
              r.next();
              require(
                  r.getLong(1) < 200 && r.getLong(2) < 256L * 1024 * 1024,
                  409,
                  "Tài khoản đã đạt giới hạn lưu ảnh thử nghiệm.");
            }
          }
          byte[] bytes = read(x, 1572864);
          require(bytes.length > 4, 400, "Ảnh rỗng.");
          String mime =
              (bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8)
                  ? "image/jpeg"
                  : (bytes[0] == (byte) 0x89
                          && bytes[1] == 0x50
                          && bytes[2] == 0x4e
                          && bytes[3] == 0x47)
                      ? "image/png"
                      : "";
          require(!mime.isEmpty(), 400, "Định dạng ảnh không được hỗ trợ.");
          try (var imageInput =
              javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = javax.imageio.ImageIO.getImageReaders(imageInput);
            require(readers.hasNext(), 400, "Không đọc được ảnh.");
            var reader = readers.next();
            try {
              reader.setInput(imageInput);
              require(
                  reader.getWidth(0) > 0
                      && reader.getHeight(0) > 0
                      && reader.getWidth(0) <= 2048
                      && reader.getHeight(0) <= 2048,
                  400,
                  "Ảnh vượt kích thước cho phép.");
              require(reader.read(0) != null, 400, "Không đọc được ảnh.");
            } finally {
              reader.dispose();
            }
          }
          UUID id = UUID.randomUUID();
          try (var q =
              c.prepareStatement(
                  "INSERT INTO media(id,owner_phone,category,mime,content,sha256)"
                      + " VALUES(?,?,?,?,?,?)")) {
            q.setObject(1, id);
            q.setString(2, phone);
            q.setString(3, cat.name());
            q.setString(4, mime);
            q.setBytes(5, bytes);
            q.setString(6, hashBytes(bytes));
            q.executeUpdate();
          }
          c.commit();
          respond(x, 200, new JSONObject().put("url", BASE + "/v1/media/" + id));
          return;
        }
        if (path.startsWith("/v1/media/") && method.equals("GET")) {
          UUID id = UUID.fromString(path.substring("/v1/media/".length()));
          String ref = BASE + path;
          try (var q =
              c.prepareStatement("SELECT owner_phone,mime,content FROM media WHERE id=?")) {
            q.setObject(1, id);
            try (var r = q.executeQuery()) {
              require(r.next(), 404, "Không tìm thấy ảnh.");
              require(d.canViewMedia(r.getString(1), ref), 403, "Không có quyền xem ảnh.");
              String mime = r.getString(2);
              byte[] content = r.getBytes(3);
              c.commit();
              send(x, 200, mime, content);
              return;
            }
          }
        }
        throw new Failure(404, "Đường dẫn không tồn tại.");
      }
    } catch (Failure e) {
      try {
        respond(x, e.status, new JSONObject().put("error", e.getMessage()));
      } catch (IOException ignored) {
      }
    } catch (JSONException | IllegalArgumentException e) {
      try {
        respond(x, 400, new JSONObject().put("error", "Dữ liệu yêu cầu không hợp lệ."));
      } catch (IOException ignored) {
      }
    } catch (Exception e) {
      System.err.println("API error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
      try {
        respond(
            x,
            503,
            new JSONObject().put("error", "Server chưa xử lý được yêu cầu. Vui lòng thử lại."));
      } catch (IOException ignored) {
      }
    } finally {
      x.close();
    }
  }

  public static void main(String[] args) throws Exception {
    System.setProperty("sun.net.httpserver.maxReqTime", "30");
    System.setProperty("sun.net.httpserver.maxRspTime", "30");
    System.setProperty("sun.net.httpserver.maxConnections", "128");
    initialize();
    HttpServer server =
        HttpServer.create(
            new InetSocketAddress(
                System.getenv().getOrDefault("BIND_HOST", "127.0.0.1"),
                Integer.parseInt(System.getenv().getOrDefault("PORT", "18087"))),
            64);
    server.createContext("/", Server::handle);
    server.setExecutor(Executors.newFixedThreadPool(12));
    server.start();
    System.out.println("GrocerGo API ready; SMS DEMO only");
  }
}
