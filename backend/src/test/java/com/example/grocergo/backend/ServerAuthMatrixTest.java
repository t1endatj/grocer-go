package com.example.grocergo.backend;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.service.ImageCategory;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Kiểm thử ma trận phân quyền (4 vai trò x 6 tài nguyên), chặn trường cấm và kiểm tra hạn khiếu
 * nại 2 giờ bằng đồng hồ server trực tiếp trên Server.Domain (NEW-03 / TC-17, 18).
 */
public class ServerAuthMatrixTest {
  private static final String CUSTOMER_1 = "0900000000";
  private static final String CUSTOMER_2 = "0919999999";
  private static final String ADMIN = "0900000001";
  private static final String SELLER_A = "0900000002"; // S01 - Sạp Rau Cô Lan
  private static final String SELLER_B = "0900000003"; // S02 - Sạp Cá Anh Tư
  private static final String DRIVER_1 = "0900000007"; // T01
  private static final String DRIVER_2 = "0900000008"; // T02

  /** Mô phỏng kho trạng thái shared/admin trong bộ nhớ giống bảng domain_state của PostgreSQL. */
  private static final class MemoryBackend {
    String shared;
    String admin;
    final AtomicLong clock = new AtomicLong(1_778_400_000_000L); // mốc cố định
    final Map<String, String> media = new HashMap<>();

    MemoryBackend() {
      Server.Prefs p = new Server.Prefs();
      DemoStore seed = new DemoStore(p);
      seed.accounts().register(CUSTOMER_2, "123456", DemoAccounts.Role.CUSTOMER, "Khách 2", "");
      seed.accounts().logout();
      seed.save();
      seed.admin().save();
      shared = p.getString(Server.STATE, "{}");
      admin = p.getString(Server.ADMIN, "{}");
    }

    Server.Domain as(String phone) {
      return new Server.Domain(shared, admin, phone, clock::get, media);
    }

    void commit(Server.Domain d) {
      d.store.save();
      d.store.admin().save();
      JSONObject s = new JSONObject(d.prefs.getString(Server.STATE, "{}"));
      s.remove("phone");
      shared = s.toString();
      admin = d.prefs.getString(Server.ADMIN, "{}");
    }

    Object exec(String phone, String op, Object... args) throws Exception {
      Server.Domain d = as(phone);
      JSONArray a = new JSONArray();
      for (Object arg : args) a.put(JSONObject.wrap(arg));
      JSONObject body =
          new JSONObject()
              .put("op", op)
              .put("args", a)
              .put("adminVersion", Server.hash(d.prefs.getString(Server.ADMIN, "{}")));
      Object result = d.command(op, a, body);
      commit(d);
      return result;
    }

    int execStatus(String phone, String op, JSONObject extraBody, Object... args) {
      Server.Domain d = as(phone);
      JSONArray a = new JSONArray();
      for (Object arg : args) a.put(JSONObject.wrap(arg));
      JSONObject body = new JSONObject().put("op", op).put("args", a);
      if (extraBody != null) {
        for (String key : extraBody.keySet()) body.put(key, extraBody.get(key));
      }
      try {
        Object result = d.command(op, a, body);
        if (Boolean.FALSE.equals(result)) return 409;
        commit(d);
        return 200;
      } catch (Server.Failure f) {
        return f.status;
      } catch (Exception e) {
        throw new AssertionError("Unexpected exception", e);
      }
    }

    String upload(String phone, ImageCategory cat) {
      String url = Server.BASE + "/v1/media/" + UUID.randomUUID();
      media.put(url, phone + ":" + cat.name());
      return url;
    }
  }

  private int createDispatchedOrderForShopA(MemoryBackend db) {
    // Đặt đơn thật qua Server.Domain: sản phẩm 1 (Dưa leo baby -> Sạp Rau Cô Lan)
    long tomorrow = com.example.grocergo.data.DeliveryWindows.day(db.clock.get(), 1);
    assertEquals(200, db.execStatus(CUSTOMER_1, "add", null, 1, 500, ""));
    assertEquals(200, db.execStatus(CUSTOMER_1, "chooseDelivery", null, tomorrow, "08:30 – 10:00"));
    try {
      int orderNo = (Integer) db.exec(CUSTOMER_1, "placeOrder");
      Server.Domain d = db.as(CUSTOMER_1);
      d.store.orders().dispatchDue(db.clock.get() + 20_000L);
      db.commit(d);
      return orderNo;
    } catch (Exception e) {
      throw new AssertionError(e);
    }
  }

  // --- Ma trận 4 vai trò x 6 endpoint: users, orders, subOrders, wallets, complaints, trips ---

  @Test
  public void matrix_01_usersAndProfilesIsolationAndWritePermissions() throws Exception {
    MemoryBackend db = new MemoryBackend();
    // Customer 1 sửa tên riêng: 200; nhưng Seller/Driver/Admin gọi saveCustomerName: 403
    assertEquals(200, db.execStatus(CUSTOMER_1, "saveCustomerName", null, "Khách Một"));
    assertEquals(403, db.execStatus(SELLER_A, "saveCustomerName", null, "Hack"));
    assertEquals(403, db.execStatus(DRIVER_1, "saveCustomerName", null, "Hack"));
    assertEquals(403, db.execStatus(ADMIN, "saveCustomerName", null, "Hack"));

    // Customer 2 không nhìn thấy customerNames của Customer 1 trong snapshot
    JSONObject c2Snap = db.as(CUSTOMER_2).snapshot(null);
    assertFalse(c2Snap.getJSONObject("state").getJSONObject("customerNames").has(CUSTOMER_1));

    // Seller sửa hồ sơ sạp: 200; Customer/Driver/Admin gọi saveSellerProfile: 403
    assertEquals(
        200,
        db.execStatus(
            SELLER_A, "saveSellerProfile", null, new JSONArray(List.of("Sạp Rau Cô Lan", "Chợ Thảo Điền"))));
    assertEquals(
        403,
        db.execStatus(
            CUSTOMER_1, "saveSellerProfile", null, new JSONArray(List.of("Hack", "Chợ"))));
    assertEquals(
        403,
        db.execStatus(
            DRIVER_1, "saveSellerProfile", null, new JSONArray(List.of("Hack", "Chợ"))));
    assertEquals(
        403,
        db.execStatus(ADMIN, "saveSellerProfile", null, new JSONArray(List.of("Hack", "Chợ"))));

    // Chỉ Admin được gọi admin.update (quản lý duyệt đối tác & phí)
    JSONObject adminCfg = new JSONObject(db.admin);
    JSONObject extraVer = new JSONObject().put("adminVersion", Server.hash(db.admin));
    assertEquals(403, db.execStatus(CUSTOMER_1, "admin.update", extraVer, adminCfg));
    assertEquals(403, db.execStatus(SELLER_A, "admin.update", extraVer, adminCfg));
    assertEquals(403, db.execStatus(DRIVER_1, "admin.update", extraVer, adminCfg));
    assertEquals(200, db.execStatus(ADMIN, "admin.update", extraVer, adminCfg));
  }

  @Test
  public void matrix_02_ordersAndSubOrdersVisibilityAndWritePermissions() throws Exception {
    MemoryBackend db = new MemoryBackend();
    int orderNo = createDispatchedOrderForShopA(db);

    // Đọc đơn (visibility): Customer 1 thấy, Customer 2 KHÔNG thấy, Seller A (chủ sạp) thấy,
    // Seller B KHÔNG thấy, Driver chưa thấy (chưa allReady), Admin thấy
    assertTrue(hasOrder(db.as(CUSTOMER_1).snapshot(null), orderNo));
    assertFalse(hasOrder(db.as(CUSTOMER_2).snapshot(null), orderNo));
    assertTrue(hasOrder(db.as(SELLER_A).snapshot(null), orderNo));
    assertFalse(hasOrder(db.as(SELLER_B).snapshot(null), orderNo));
    assertFalse(hasOrder(db.as(DRIVER_1).snapshot(null), orderNo));
    assertTrue(hasOrder(db.as(ADMIN).snapshot(null), orderNo));

    // Ghi subOrder: chỉ Seller A được accept/weigh/price/attach(SCALE)/prepare
    assertEquals(403, db.execStatus(CUSTOMER_1, "acceptStop", null, orderNo, 0));
    assertEquals(404, db.execStatus(SELLER_B, "acceptStop", null, orderNo, 0)); // không thấy đơn
    assertEquals(404, db.execStatus(DRIVER_1, "acceptStop", null, orderNo, 0));
    assertEquals(403, db.execStatus(ADMIN, "acceptStop", null, orderNo, 0));
    assertEquals(200, db.execStatus(SELLER_A, "acceptStop", null, orderNo, 0));

    // Khi đã ACCEPTED: Seller A cập nhật cân/giá/ảnh được; các vai khác bị chặn
    assertEquals(403, db.execStatus(CUSTOMER_1, "updateWeight", null, orderNo, 0, 0, 500));
    assertEquals(403, db.execStatus(ADMIN, "updateWeight", null, orderNo, 0, 0, 500));
    assertEquals(200, db.execStatus(SELLER_A, "updateWeight", null, orderNo, 0, 0, 500));
    assertEquals(200, db.execStatus(SELLER_A, "updateActualPrice", null, orderNo, 0, 0, 18000));
    String scaleUrl = db.upload(SELLER_A, ImageCategory.SCALE);
    assertEquals(
        200,
        db.execStatus(
            SELLER_A,
            "attachPhotos",
            null,
            orderNo,
            "SCALE",
            0,
            new JSONArray(List.of(scaleUrl)),
            true));
    assertEquals(200, db.execStatus(SELLER_A, "prepareStop", null, orderNo, 0));

    // Sau khi READY: updateWeight / updateActualPrice phải bị chặn 409
    assertEquals(409, db.execStatus(SELLER_A, "updateWeight", null, orderNo, 0, 0, 510));
    assertEquals(409, db.execStatus(SELLER_A, "updateActualPrice", null, orderNo, 0, 0, 19000));
  }

  @Test
  public void matrix_03_walletsIsolationAndPermissions() {
    MemoryBackend db = new MemoryBackend();
    // Chỉ Customer được nạp ví preset; Seller/Driver/Admin bị 403
    assertEquals(200, db.execStatus(CUSTOMER_1, "topUp", null, 50000));
    assertEquals(403, db.execStatus(SELLER_A, "topUp", null, 50000));
    assertEquals(403, db.execStatus(DRIVER_1, "topUp", null, 50000));
    assertEquals(403, db.execStatus(ADMIN, "topUp", null, 50000));

    // Snapshot ví chỉ trả cho Customer, và chỉ chứa topUp của chính tài khoản đó
    JSONObject c1Snap = db.as(CUSTOMER_1).snapshot(null);
    assertFalse(c1Snap.isNull("wallet"));
    assertEquals(50000, c1Snap.getJSONObject("state").getJSONObject("walletTopUps").getInt(CUSTOMER_1));

    JSONObject c2Snap = db.as(CUSTOMER_2).snapshot(null);
    assertFalse(c2Snap.getJSONObject("state").getJSONObject("walletTopUps").has(CUSTOMER_1));
    assertTrue(db.as(SELLER_A).snapshot(null).isNull("wallet"));
    assertTrue(db.as(DRIVER_1).snapshot(null).isNull("wallet"));
    assertTrue(db.as(ADMIN).snapshot(null).isNull("wallet"));
  }

  @Test
  public void matrix_04_tripsAndComplaintsPermissions() {
    MemoryBackend db = new MemoryBackend();
    int orderNo = createDispatchedOrderForShopA(db);

    // Sạp A chốt READY
    assertEquals(200, db.execStatus(SELLER_A, "acceptStop", null, orderNo, 0));
    assertEquals(200, db.execStatus(SELLER_A, "updateWeight", null, orderNo, 0, 0, 500));
    assertEquals(200, db.execStatus(SELLER_A, "updateActualPrice", null, orderNo, 0, 0, 18000));
    String scaleUrl = db.upload(SELLER_A, ImageCategory.SCALE);
    assertEquals(
        200,
        db.execStatus(
            SELLER_A, "attachPhotos", null, orderNo, "SCALE", 0, new JSONArray(List.of(scaleUrl)), true));
    assertEquals(200, db.execStatus(SELLER_A, "prepareStop", null, orderNo, 0));

    // Chuyến sẵn sàng: Driver thấy; Customer/Seller/Admin không được claimTrip (403)
    assertTrue(hasOrder(db.as(DRIVER_1).snapshot(null), orderNo));
    assertEquals(403, db.execStatus(CUSTOMER_1, "claimTrip", null, orderNo));
    assertEquals(403, db.execStatus(SELLER_A, "claimTrip", null, orderNo));
    assertEquals(403, db.execStatus(ADMIN, "claimTrip", null, orderNo));
    assertEquals(200, db.execStatus(DRIVER_1, "claimTrip", null, orderNo));

    // Driver 2 không được pickup hoặc finish chuyến của Driver 1 (404 vì không thấy chuyến đã nhận)
    assertEquals(404, db.execStatus(DRIVER_2, "pickupStop", null, orderNo, 0));
    assertEquals(404, db.execStatus(DRIVER_2, "finishTrip", null, orderNo));

    // Driver 1 hoàn tất chuyến
    assertEquals(200, db.execStatus(DRIVER_1, "pickupStop", null, orderNo, 0));
    String handoverUrl = db.upload(DRIVER_1, ImageCategory.HANDOVER);
    assertEquals(
        200,
        db.execStatus(
            DRIVER_1, "attachPhotos", null, orderNo, "HANDOVER", -1, new JSONArray(List.of(handoverUrl)), true));
    assertEquals(200, db.execStatus(DRIVER_1, "finishTrip", null, orderNo));

    // Khiếu nại: chỉ Customer chủ đơn được gửi; Seller/Driver/Admin/Customer 2 bị chặn
    String compUrl = db.upload(CUSTOMER_1, ImageCategory.COMPLAINT);
    assertEquals(
        200,
        db.execStatus(
            CUSTOMER_1, "attachPhotos", null, orderNo, "COMPLAINT", -1, new JSONArray(List.of(compUrl)), true));
    assertEquals(403, db.execStatus(SELLER_A, "submitComplaint", null, orderNo, 0, "Fake"));
    assertEquals(403, db.execStatus(DRIVER_1, "submitComplaint", null, orderNo, 0, "Fake"));
    assertEquals(403, db.execStatus(ADMIN, "submitComplaint", null, orderNo, 0, "Fake"));
    assertEquals(404, db.execStatus(CUSTOMER_2, "submitComplaint", null, orderNo, 0, "Fake"));
    assertEquals(200, db.execStatus(CUSTOMER_1, "submitComplaint", null, orderNo, 0, "Dập nát"));

    // Duyệt khiếu nại: chỉ Admin được resolveComplaint; Customer/Seller/Driver bị 403
    assertEquals(403, db.execStatus(CUSTOMER_1, "resolveComplaint", null, orderNo, 0, true));
    assertEquals(403, db.execStatus(SELLER_A, "resolveComplaint", null, orderNo, 0, true));
    assertEquals(403, db.execStatus(DRIVER_1, "resolveComplaint", null, orderNo, 0, true));
    assertEquals(200, db.execStatus(ADMIN, "resolveComplaint", null, orderNo, 0, true));
    // Gọi duyệt lần 2 -> 409 (idempotent / chặn duyệt trùng)
    assertEquals(409, db.execStatus(ADMIN, "resolveComplaint", null, orderNo, 0, true));
  }

  // --- Cấm mọi vai trò gửi/ghi deliveryFee, commissionPercent, totalAmount, walletBalance ---

  @Test
  public void matrix_05_noRoleCanInjectForbiddenFinancialFields() {
    MemoryBackend db = new MemoryBackend();
    String[] roles = {CUSTOMER_1, SELLER_A, DRIVER_1, ADMIN};
    String[] forbiddenFields = {"deliveryFee", "commissionPercent", "totalAmount", "walletBalance"};

    for (String phone : roles) {
      for (String field : forbiddenFields) {
        JSONObject extra = new JSONObject().put(field, 0);
        assertEquals(
            "Vai " + phone + " phải bị chặn khi gửi " + field,
            400,
            db.execStatus(phone, "topUp", extra, 50000));
      }
      // Lệnh giả mạo không nằm trong whitelist cũng bị 400
      assertEquals(400, db.execStatus(phone, "setWalletBalance", null, 9999999));
      assertEquals(400, db.execStatus(phone, "setDeliveryFee", null, 8001, 0));
    }
  }

  // --- Khiếu nại: server tự kiểm tra hạn 2 giờ bằng đồng hồ server (đúng 2h nhận, +1ms từ chối) ---

  @Test
  public void matrix_06_serverClockEnforcesExactTwoHourComplaintWindow() {
    // Trường hợp 1: đúng 2 giờ (7.200.000 ms) -> được chấp nhận (200)
    MemoryBackend dbExact = new MemoryBackend();
    int orderExact = prepareDeliveredOrderWithComplaintPhoto(dbExact, 1_778_400_000_000L);
    dbExact.clock.set(1_778_400_000_000L + 7_200_000L); // đúng 2h
    assertEquals(200, dbExact.execStatus(CUSTOMER_1, "submitComplaint", null, orderExact, 0, "Đúng hạn 2h"));

    // Trường hợp 2: quá hạn +1 ms (7.200.001 ms) -> bị từ chối (409)
    MemoryBackend dbExpired = new MemoryBackend();
    int orderExpired = prepareDeliveredOrderWithComplaintPhoto(dbExpired, 1_778_400_000_000L);
    dbExpired.clock.set(1_778_400_000_000L + 7_200_001L); // quá 2h + 1ms
    assertEquals(
        409, dbExpired.execStatus(CUSTOMER_1, "submitComplaint", null, orderExpired, 0, "Quá hạn 1ms"));

    // Snapshot luôn đính kèm serverTime để client đồng bộ giờ server (NEW-07)
    JSONObject snap = dbExpired.as(CUSTOMER_1).snapshot(null);
    assertEquals(1_778_400_000_000L + 7_200_001L, snap.getLong("serverTime"));
  }

  private int prepareDeliveredOrderWithComplaintPhoto(MemoryBackend db, long deliveredAt) {
    int orderNo = createDispatchedOrderForShopA(db);
    Server.Domain d = db.as(CUSTOMER_1);
    Order o = d.store.orders().findExact(orderNo);
    o.weights[0] = 500;
    o.actualPrices[0] = 18000;
    o.stops.get(0).state = StopState.PICKED;
    o.claimed = true;
    o.delivered = true;
    o.deliveredAt = deliveredAt;
    String compUrl = db.upload(CUSTOMER_1, ImageCategory.COMPLAINT);
    o.photos.replaceComplaintPhotos(Collections.singletonList(compUrl));
    db.commit(d);
    return orderNo;
  }

  @Test
  public void r4New01_attachScalePhotosRejectedOnPendingReadyAndDeliveredStops() {
    MemoryBackend db = new MemoryBackend();
    int orderNo = createDispatchedOrderForShopA(db);

    // 1. PENDING stop -> 409, order JSON identical
    String pendUrl = db.upload(SELLER_A, ImageCategory.SCALE);
    String jsonBeforePending = findOrderJson(db.as(SELLER_A).snapshot(null), orderNo).toString();
    assertEquals(
        409,
        db.execStatus(
            SELLER_A,
            "attachPhotos",
            null,
            orderNo,
            "SCALE",
            0,
            new JSONArray(List.of(pendUrl)),
            true));
    assertEquals(jsonBeforePending, findOrderJson(db.as(SELLER_A).snapshot(null), orderNo).toString());

    // 2. ACCEPTED stop -> 200 and saves scaleA_url
    assertEquals(200, db.execStatus(SELLER_A, "acceptStop", null, orderNo, 0));
    assertEquals(200, db.execStatus(SELLER_A, "updateWeight", null, orderNo, 0, 0, 500));
    assertEquals(200, db.execStatus(SELLER_A, "updateActualPrice", null, orderNo, 0, 0, 18000));
    String scaleAUrl = db.upload(SELLER_A, ImageCategory.SCALE);
    assertEquals(
        200,
        db.execStatus(
            SELLER_A,
            "attachPhotos",
            null,
            orderNo,
            "SCALE",
            0,
            new JSONArray(List.of(scaleAUrl)),
            true));
    assertEquals(200, db.execStatus(SELLER_A, "prepareStop", null, orderNo, 0));

    // 3. READY stop -> 409, scalePhotos[0] unchanged, order JSON identical
    String scaleAUrl2 = db.upload(SELLER_A, ImageCategory.SCALE);
    String jsonBeforeReady = findOrderJson(db.as(SELLER_A).snapshot(null), orderNo).toString();
    assertEquals(
        409,
        db.execStatus(
            SELLER_A,
            "attachPhotos",
            null,
            orderNo,
            "SCALE",
            0,
            new JSONArray(List.of(scaleAUrl2)),
            true));
    JSONObject afterReady = findOrderJson(db.as(SELLER_A).snapshot(null), orderNo);
    assertEquals(scaleAUrl, afterReady.getJSONArray("scalePhotos").getString(0));
    assertEquals(jsonBeforeReady, afterReady.toString());

    // 4. DELIVERED (PICKED stop) -> 409, order JSON identical
    assertEquals(200, db.execStatus(DRIVER_1, "claimTrip", null, orderNo));
    assertEquals(200, db.execStatus(DRIVER_1, "pickupStop", null, orderNo, 0));
    String handoverUrl = db.upload(DRIVER_1, ImageCategory.HANDOVER);
    assertEquals(
        200,
        db.execStatus(
            DRIVER_1,
            "attachPhotos",
            null,
            orderNo,
            "HANDOVER",
            -1,
            new JSONArray(List.of(handoverUrl)),
            true));
    assertEquals(200, db.execStatus(DRIVER_1, "finishTrip", null, orderNo));

    String scaleAUrl3 = db.upload(SELLER_A, ImageCategory.SCALE);
    String jsonBeforeDelivered = findOrderJson(db.as(SELLER_A).snapshot(null), orderNo).toString();
    assertEquals(
        409,
        db.execStatus(
            SELLER_A,
            "attachPhotos",
            null,
            orderNo,
            "SCALE",
            0,
            new JSONArray(List.of(scaleAUrl3)),
            true));
    JSONObject afterDelivered = findOrderJson(db.as(SELLER_A).snapshot(null), orderNo);
    assertEquals(scaleAUrl, afterDelivered.getJSONArray("scalePhotos").getString(0));
    assertEquals(jsonBeforeDelivered, afterDelivered.toString());
  }

  @Test
  public void r4New02_mediaAccessIsolationAcrossSellersDriversCustomersAndAdmin() throws Exception {
    MemoryBackend db = new MemoryBackend();
    long tomorrow = com.example.grocergo.data.DeliveryWindows.day(db.clock.get(), 1);
    assertEquals(200, db.execStatus(CUSTOMER_1, "add", null, 1, 500, "rau")); // Sạp Rau Cô Lan (SELLER_A)
    assertEquals(200, db.execStatus(CUSTOMER_1, "add", null, 4, 500, "ca"));  // Sạp Cá Anh Tư (SELLER_B)
    assertEquals(200, db.execStatus(CUSTOMER_1, "chooseDelivery", null, tomorrow, "08:30 – 10:00"));
    int orderNo = (Integer) db.exec(CUSTOMER_1, "placeOrder");
    Server.Domain dispatchDom = db.as(CUSTOMER_1);
    dispatchDom.store.orders().dispatchDue(db.clock.get() + 20_000L);
    db.commit(dispatchDom);

    // Stop 0 = SELLER_A (line 0), Stop 1 = SELLER_B (line 1)
    assertEquals(200, db.execStatus(SELLER_A, "acceptStop", null, orderNo, 0));
    assertEquals(200, db.execStatus(SELLER_A, "fillSampleMeasurements", null, orderNo, 0));
    String scaleAUrl = db.upload(SELLER_A, ImageCategory.SCALE);
    assertEquals(
        200,
        db.execStatus(
            SELLER_A, "attachPhotos", null, orderNo, "SCALE", 0, new JSONArray(List.of(scaleAUrl)), true));
    assertEquals(200, db.execStatus(SELLER_A, "prepareStop", null, orderNo, 0));

    assertEquals(200, db.execStatus(SELLER_B, "acceptStop", null, orderNo, 1));
    assertEquals(200, db.execStatus(SELLER_B, "fillSampleMeasurements", null, orderNo, 1));
    String scaleBUrl = db.upload(SELLER_B, ImageCategory.SCALE);
    assertEquals(
        200,
        db.execStatus(
            SELLER_B, "attachPhotos", null, orderNo, "SCALE", 1, new JSONArray(List.of(scaleBUrl)), true));
    assertEquals(200, db.execStatus(SELLER_B, "prepareStop", null, orderNo, 1));

    // Driver 1 claims, picks up, uploads handover, finishes
    assertEquals(200, db.execStatus(DRIVER_1, "claimTrip", null, orderNo));
    assertEquals(200, db.execStatus(DRIVER_1, "pickupStop", null, orderNo, 0));
    assertEquals(200, db.execStatus(DRIVER_1, "pickupStop", null, orderNo, 1));
    String handoverUrl = db.upload(DRIVER_1, ImageCategory.HANDOVER);
    assertEquals(
        200,
        db.execStatus(
            DRIVER_1,
            "attachPhotos",
            null,
            orderNo,
            "HANDOVER",
            -1,
            new JSONArray(List.of(handoverUrl)),
            true));
    assertEquals(200, db.execStatus(DRIVER_1, "finishTrip", null, orderNo));

    // Customer 1 attaches complaint photo & files complaint against line 0 (SELLER_A)
    String compUrl = db.upload(CUSTOMER_1, ImageCategory.COMPLAINT);
    assertEquals(
        200,
        db.execStatus(
            CUSTOMER_1,
            "attachPhotos",
            null,
            orderNo,
            "COMPLAINT",
            -1,
            new JSONArray(List.of(compUrl)),
            true));
    // Before submitComplaint (complaintLine == -1): neither seller can view complaint photo
    assertFalse(db.as(SELLER_A).canViewMedia(CUSTOMER_1, compUrl));
    assertFalse(db.as(SELLER_B).canViewMedia(CUSTOMER_1, compUrl));

    assertEquals(200, db.execStatus(CUSTOMER_1, "submitComplaint", null, orderNo, 0, "Rau dập"));

    // 1. Scale A photo: SELLER_A, CUSTOMER_1, DRIVER_1, ADMIN allowed; SELLER_B, CUSTOMER_2, DRIVER_2 denied
    assertTrue(db.as(SELLER_A).canViewMedia(SELLER_A, scaleAUrl));
    assertFalse("Seller B must NOT view Seller A scale photo", db.as(SELLER_B).canViewMedia(SELLER_A, scaleAUrl));
    assertTrue(db.as(CUSTOMER_1).canViewMedia(SELLER_A, scaleAUrl));
    assertFalse(db.as(CUSTOMER_2).canViewMedia(SELLER_A, scaleAUrl));
    assertTrue(db.as(DRIVER_1).canViewMedia(SELLER_A, scaleAUrl));
    assertFalse(db.as(DRIVER_2).canViewMedia(SELLER_A, scaleAUrl));
    assertTrue(db.as(ADMIN).canViewMedia(SELLER_A, scaleAUrl));

    // 2. Scale B photo: SELLER_B, CUSTOMER_1, ADMIN allowed; SELLER_A, CUSTOMER_2 denied
    assertTrue(db.as(SELLER_B).canViewMedia(SELLER_B, scaleBUrl));
    assertFalse("Seller A must NOT view Seller B scale photo", db.as(SELLER_A).canViewMedia(SELLER_B, scaleBUrl));
    assertTrue(db.as(CUSTOMER_1).canViewMedia(SELLER_B, scaleBUrl));
    assertFalse(db.as(CUSTOMER_2).canViewMedia(SELLER_B, scaleBUrl));
    assertTrue(db.as(ADMIN).canViewMedia(SELLER_B, scaleBUrl));

    // 3. Handover photo: only CUSTOMER_1, DRIVER_1, ADMIN allowed; Sellers & other users denied
    assertTrue(db.as(CUSTOMER_1).canViewMedia(DRIVER_1, handoverUrl));
    assertTrue(db.as(DRIVER_1).canViewMedia(DRIVER_1, handoverUrl));
    assertTrue(db.as(ADMIN).canViewMedia(DRIVER_1, handoverUrl));
    assertFalse(db.as(SELLER_A).canViewMedia(DRIVER_1, handoverUrl));
    assertFalse(db.as(SELLER_B).canViewMedia(DRIVER_1, handoverUrl));
    assertFalse(db.as(DRIVER_2).canViewMedia(DRIVER_1, handoverUrl));
    assertFalse(db.as(CUSTOMER_2).canViewMedia(DRIVER_1, handoverUrl));

    // 4. Complaint photo (on line 0 = SELLER_A): CUSTOMER_1, ADMIN, SELLER_A allowed; SELLER_B, DRIVER_1, CUSTOMER_2 denied
    assertTrue(db.as(CUSTOMER_1).canViewMedia(CUSTOMER_1, compUrl));
    assertTrue(db.as(ADMIN).canViewMedia(CUSTOMER_1, compUrl));
    assertTrue(db.as(SELLER_A).canViewMedia(CUSTOMER_1, compUrl));
    assertFalse("Seller B must NOT view complaint targeting Seller A", db.as(SELLER_B).canViewMedia(CUSTOMER_1, compUrl));
    assertFalse(db.as(DRIVER_1).canViewMedia(CUSTOMER_1, compUrl));
    assertFalse(db.as(CUSTOMER_2).canViewMedia(CUSTOMER_1, compUrl));
  }

  private static JSONObject findOrderJson(JSONObject snapshot, int number) {
    JSONArray orders = snapshot.getJSONObject("state").getJSONArray("orders");
    for (int i = 0; i < orders.length(); i++) {
      JSONObject item = orders.getJSONObject(i);
      if (item.getInt("number") == number) return item;
    }
    throw new AssertionError("Order not found in snapshot: " + number);
  }

  private static boolean hasOrder(JSONObject snapshot, int number) {
    JSONArray orders = snapshot.getJSONObject("state").getJSONArray("orders");
    for (int i = 0; i < orders.length(); i++) {
      if (orders.getJSONObject(i).getInt("number") == number) return true;
    }
    return false;
  }
}
