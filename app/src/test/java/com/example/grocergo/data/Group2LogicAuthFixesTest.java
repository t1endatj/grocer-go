package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.auth.AuthScreens;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.After;
import org.junit.Test;

/** Unit tests cho Nhóm 2 (Logic và phân quyền): NEW-04, NEW-05, NEW-07, TC-12. */
public class Group2LogicAuthFixesTest {
  @After
  public void tearDown() {
    DeliveryWindows.resetServerTime();
  }

  private DemoStore store() {
    Map<String, String> saved = new HashMap<>();
    Object editor =
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class[] {SharedPreferences.Editor.class},
            (p, m, a) -> {
              if (m.getName().equals("putString")) saved.put((String) a[0], (String) a[1]);
              if (m.getReturnType() == SharedPreferences.Editor.class) return p;
              return m.getReturnType() == boolean.class ? true : null;
            });
    SharedPreferences prefs =
        (SharedPreferences)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[] {SharedPreferences.class},
                (p, m, a) -> {
                  if (m.getName().equals("getString"))
                    return saved.getOrDefault(a[0], (String) a[1]);
                  if (m.getName().equals("edit")) return editor;
                  return null;
                });
    return new DemoStore(prefs);
  }

  private Product weightProduct(int id, String name, String shop, int pricePerKg) {
    return new Product(
        id,
        name,
        MEAT,
        0,
        pricePerKg,
        1000,
        "kg",
        shop,
        "VN",
        "Mát",
        "",
        new String[] {"Để nguyên"},
        new int[] {0});
  }

  private Product dryProduct(int id, String name, String shop, int price) {
    return new Product(
        id,
        name,
        DRY_GOODS,
        0,
        price,
        1,
        "gói",
        shop,
        "VN",
        "Khô",
        "",
        new String[] {"Để nguyên"},
        new int[] {0});
  }

  private Order setupAcceptedStopForShopA(DemoStore s) {
    // Sạp A = S01 ("Sạp Rau Cô Lan", phone 0900000002), Sạp B = S02 ("Sạp Cá Anh Tư", phone 0900000003)
    Order order =
        new Order(
            4001,
            Collections.singletonList(
                new Line(weightProduct(970, "Thịt tươi", "Sạp Rau Cô Lan", 100000), 0, 1000, "", 100000)),
            s.address(),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    order.dispatch();
    s.orders().add(order);
    assertTrue(s.accounts().login("0900000002", "123456")); // Sạp A nhận đơn
    s.orders().acceptStop(order, 0);
    assertEquals(StopState.ACCEPTED, order.stops().get(0).state());
    return order;
  }

  // --- NEW-04 / TC-16: Sạp B gọi 6 thao tác trên đơn con của Sạp A đều bị từ chối ---

  @Test
  public void new04_sellerBCannotAcceptSellerAStop() {
    DemoStore s = store();
    Order order =
        new Order(
            4000,
            Collections.singletonList(
                new Line(weightProduct(969, "Thịt tươi", "Sạp Rau Cô Lan", 100000), 0, 1000, "", 100000)),
            s.address(),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    order.dispatch();
    s.orders().add(order);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.orders().acceptStop(order, 0);
    assertEquals(StopState.PENDING, order.stops().get(0).state());
  }

  @Test
  public void new04_sellerBCannotFillSampleMeasurementsOnSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.orders().fillSampleMeasurements(order, 0);
    assertEquals(0, order.weighedGrams(0));
    assertEquals(0, order.enteredPrice(0));
  }

  @Test
  public void new04_sellerBCannotUpdateWeightOnSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.orders().updateWeight(order, 0, 0, 1020);
    assertEquals(0, order.weighedGrams(0));
  }

  @Test
  public void new04_sellerBCannotUpdateActualPriceOnSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.orders().updateActualPrice(order, 0, 0, 102000);
    assertEquals(0, order.enteredPrice(0));
  }

  @Test
  public void new04_sellerBCannotAttachScalePhotosOnSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.orders().attachPhotos(order, ImageCategory.SCALE, 0, Collections.singletonList("fake://scale.jpg"), true);
    assertFalse(order.hasScalePhoto(0));
    assertTrue(order.scalePhotos(0).isEmpty());
  }

  @Test
  public void new04_sellerBCannotReportOutOfStockOnSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);

    assertTrue(s.accounts().login("0900000003", "123456")); // Sạp B
    s.reportOutOfStock(order, 0, 0);
    assertFalse(order.isCancelledLine(0));
    assertEquals("Sạp Rau Cô Lan", order.assignedShop(0));
    assertEquals(StopState.ACCEPTED, order.stops().get(0).state());
  }

  @Test
  public void new04_sellerBCannotPrepareSellerAStop() {
    DemoStore s = store();
    Order order = setupAcceptedStopForShopA(s);
    // Sạp A tự điền cân, giá, ảnh hợp lệ trước
    s.orders().updateWeight(order, 0, 0, 1000);
    s.orders().updateActualPrice(order, 0, 0, 100000);
    s.orders().attachPhotos(order, ImageCategory.SCALE, 0, Collections.singletonList("local://ok.jpg"), true);

    // Sạp B không thể chốt READY dù dữ liệu đã đủ
    assertTrue(s.accounts().login("0900000003", "123456"));
    assertFalse(s.orders().prepareStop(order, 0));
    assertEquals(StopState.ACCEPTED, order.stops().get(0).state());
  }

  // --- NEW-04 / TC-19: Bản release không có nút "Tài khoản dùng thử" và không lộ OTP cố định 123456 ---

  @Test
  public void new04_releaseBuildHidesDemoButtonAndFixedOtp() {
    assertTrue(AuthScreens.showDemoControls(true));
    assertEquals("123456", AuthScreens.sampleOtpForBuild(true));

    assertFalse(AuthScreens.showDemoControls(false));
    assertEquals("", AuthScreens.sampleOtpForBuild(false));
  }

  // --- NEW-05 / TC-39: Phá hòa 4.00 sao theo lượt đánh giá rồi đến id ---

  private void addDeliveredShopReviews(DemoStore s, String shop, int count, int stars) {
    for (int i = 0; i < count; i++) {
      Order past =
          new Order(
              5000 + i + Math.abs(shop.hashCode() % 1000),
              Collections.singletonList(new Line(dryProduct(980, "Đồ mẫu", shop, 20000), 0, 1, "", 20000)),
              s.address(),
              0,
              0,
              0,
              FeePolicy.DEFAULT);
      past.stops.get(0).state = StopState.PICKED;
      past.stops.get(0).rating = stars;
      past.claimed = true;
      past.delivered = true;
      past.deliveredAt = 1000L + i;
      s.orders().add(past);
    }
  }

  @Test
  public void new05_fourStarTieBreaksByReviewCountThenId() {
    DemoStore s = store();
    // Tạo 2 sạp mới đặt cùng tọa độ chính xác cách địa chỉ giao ~1.0 km
    // Địa chỉ giao: THAO_DIEN (10.803, 106.734). Điểm cách đúng ~1.0 km: (10.812, 106.734)
    String sameCoord = "Chợ Test · Sạp 1 · 10.81200, 106.73400";
    assertTrue(s.accounts().register("0912000001", "123456", DemoAccounts.Role.SELLER, "Sạp B (2 lượt)", sameCoord));
    assertTrue(s.accounts().register("0912000002", "123456", DemoAccounts.Role.SELLER, "Sạp A (10 lượt)", sameCoord));
    // Admin duyệt cả 2 sạp
    assertTrue(s.accounts().login("0900000001", "123456"));
    AdminStore.Partner shopB = s.admin().partnerForPhone("0912000001");
    AdminStore.Partner shopA = s.admin().partnerForPhone("0912000002");
    assertNotNull(shopB);
    assertNotNull(shopA);
    shopB.status = AdminStore.PartnerStatus.APPROVED;
    shopA.status = AdminStore.PartnerStatus.APPROVED;
    s.admin().save();

    // Tạo cùng một món tươi (rau quả, department=0) với Sạp B tạo TRƯỚC (listing.id nhỏ hơn!) và Sạp A tạo SAU
    assertTrue(s.accounts().login("0912000001", "123456"));
    assertTrue(s.saveListing(null, "Rau muống kiểm thử tiebreak", 25000, 0, "kg"));
    Listing listingB = s.sellerListings().get(0);

    assertTrue(s.accounts().login("0912000002", "123456"));
    assertTrue(s.saveListing(null, "Rau muống kiểm thử tiebreak", 25000, 0, "kg"));
    Listing listingA = s.sellerListings().get(0);
    assertEquals(listingB.productId, listingA.productId);
    assertTrue("listingB phải có id nhỏ hơn để chứng minh không thắng do thứ tự", listingB.id < listingA.id);

    // Gán điểm 4.00 sao cho cả hai: Sạp A có 10 lượt, Sạp B có 2 lượt
    addDeliveredShopReviews(s, "Sạp A (10 lượt)", 10, 4);
    addDeliveredShopReviews(s, "Sạp B (2 lượt)", 2, 4);
    assertEquals(4.0, s.orders().sellerRating("Sạp A (10 lượt)"), 0.001);
    assertEquals(4.0, s.orders().sellerRating("Sạp B (2 lượt)"), 0.001);
    assertEquals(10, s.orders().sellerReviewCount("Sạp A (10 lượt)"));
    assertEquals(2, s.orders().sellerReviewCount("Sạp B (2 lượt)"));

    // Đặt hàng món này -> Sạp A (4.00; 1.0 km; 10 lượt) phải thắng Sạp B (4.00; 1.0 km; 2 lượt)
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.add(listingA.productId, 500, ""));
    Order preview = s.checkoutPreview();
    assertEquals("Sạp A (10 lượt)", preview.assignedShop(0));

    // Khi thêm 8 lượt nữa cho Sạp B (hòa cả 4.00 sao, 1.0 km, 10 lượt) -> listing.id nhỏ hơn (Sạp B) thắng ổn định
    addDeliveredShopReviews(s, "Sạp B (2 lượt)", 8, 4);
    assertEquals(10, s.orders().sellerReviewCount("Sạp B (2 lượt)"));
    Order previewTied = s.checkoutPreview();
    assertEquals("Sạp B (2 lượt)", previewTied.assignedShop(0));
  }

  // --- NEW-07 / TC-05: Ép múi giờ Asia/Ho_Chi_Minh & giờ server thắng đồng hồ máy ---

  private long vnTime(int year, int month, int day, int hour, int minute) {
    Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    cal.set(year, month - 1, day, hour, minute, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  @Test
  public void new07_serverTimeOverridesDeviceClockAndForcesHoChiMinhTimezone() {
    TimeZone previousTz = TimeZone.getDefault();
    try {
      // Kể cả khi thiết bị ở múi giờ UTC, DeliveryWindows vẫn ép Asia/Ho_Chi_Minh
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      long server1431 = vnTime(2026, 5, 10, 14, 31);
      long deviceRewound1350 = vnTime(2026, 5, 10, 13, 50);
      long baseMono = 10_000_000_000L;

      DeliveryWindows.syncServerTime(server1431, baseMono);
      long effectiveNow = DeliveryWindows.now(baseMono + 1_000_000_000L, deviceRewound1350);
      assertEquals(server1431 + 1000L, effectiveNow);

      DemoStore s = store();
      long today = DeliveryWindows.day(effectiveNow, 0);
      List<DeliveryWindows.Slot> drySlots = DeliveryWindows.slots(false, s.admin().areas);
      DeliveryWindows.Slot slot1517 = drySlots.get(3); // 15:00 – 17:00 (cutoff 14:00)
      DeliveryWindows.Slot slot1719 = drySlots.get(4); // 17:00 – 19:00 (cutoff 16:00)

      // Dù đồng hồ máy bị lùi về 13:50, UI đọc giờ server 14:31 -> khung 15:00-17:00 vẫn bị khóa (xám)
      assertFalse(slot1517.available(today, effectiveNow));
      assertTrue(slot1719.available(today, effectiveNow));
      // Nếu không đồng bộ mà tin đồng hồ máy 13:50 thì sẽ bị mở sai
      assertTrue(slot1517.available(today, deviceRewound1350));
    } finally {
      TimeZone.setDefault(previousTz);
    }
  }

  // --- TC-12: Đơn con bị hủy phải giữ bản ghi ở trạng thái CANCELLED, không làm kẹt chuyến ---

  @Test
  public void tc12_cancelledSubOrderRetainsRecordWhileTripAndFullCancelWork() {
    DemoStore s = store();
    Order order =
        new Order(
            4100,
            Arrays.asList(
                new Line(dryProduct(981, "Gạo A", "Sạp Rau Cô Lan", 30000), 0, 1, "", 30000),
                new Line(dryProduct(982, "Đồ khô B", "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            s.address(),
            0,
            1, // hủy ngay khi hết hàng
            0,
            FeePolicy.DEFAULT);
    order.customerPhone = "0900000000";
    order.walletCharged = true;
    order.dispatch();
    s.orders().add(order);

    int stopA = order.stops().get(0).shop.equals("Sạp Rau Cô Lan") ? 0 : 1;
    int stopB = 1 - stopA;
    int lineB = order.stops().get(stopB).lineIndexes().get(0);

    // Sạp A chốt READY
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(order, stopA);
    s.orders().updateActualPrice(order, stopA, order.stops().get(stopA).lineIndexes().get(0), 30000);
    assertTrue(s.orders().prepareStop(order, stopA));
    assertEquals(0L, order.readyAt);

    // Sạp B báo hết hàng dòng cuối -> bản ghi đơn con của Sạp B vẫn còn với StopState.CANCELLED
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(order, stopB, lineB);

    assertEquals(2, order.stops().size());
    assertEquals(1, order.activeStopCount());
    Stop keptA = order.activeStops().get(0);
    assertEquals("Sạp Rau Cô Lan", keptA.shop);
    assertEquals(StopState.READY, keptA.state());

    Stop cancelledB =
        order.stops().stream().filter(st -> st.shop.equals("Sạp Cá Anh Tư")).findFirst().orElse(null);
    assertNotNull(cancelledB);
    assertEquals(StopState.CANCELLED, cancelledB.state());
    assertEquals("Đã hủy", cancelledB.statusLabel());
    assertTrue(order.allReady());
    assertTrue(order.readyAt > 0L);

    // Tài xế nhận chuyến và chỉ cần lấy ở Sạp A (bỏ qua đơn con CANCELLED của Sạp B)
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertTrue(s.orders().claimTrip(order));
    int next = order.nextPickup();
    assertTrue(next >= 0);
    assertEquals("Sạp Rau Cô Lan", order.stops().get(next).shop);
    s.orders().pickupStop(order, next);
    assertEquals(-1, order.nextPickup());
    assertEquals(Stage.DELIVERING, order.stage());

    // Đơn hủy toàn bộ: vẫn giữ bản ghi CANCELLED cho cả 2 sạp, stage=CANCELLED, activeHold=0
    Order allCancel =
        new Order(
            4101,
            Arrays.asList(
                new Line(dryProduct(983, "Gạo C", "Sạp Rau Cô Lan", 30000), 0, 1, "", 30000),
                new Line(dryProduct(984, "Đồ khô D", "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            s.address(),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    allCancel.customerPhone = "0900000000";
    allCancel.walletCharged = true;
    allCancel.dispatch();
    s.orders().add(allCancel);

    int idxA = allCancel.stops().get(0).shop.equals("Sạp Rau Cô Lan") ? 0 : 1;
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.reportOutOfStock(allCancel, idxA, allCancel.stops().get(idxA).lineIndexes().get(0));

    int idxB = allCancel.stops().get(0).shop.equals("Sạp Cá Anh Tư") ? 0 : 1;
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(allCancel, idxB, allCancel.stops().get(idxB).lineIndexes().get(0));

    assertEquals(Stage.CANCELLED, allCancel.stage());
    assertEquals(0, allCancel.activeStopCount());
    assertEquals(2, allCancel.stops().size());
    assertTrue(allCancel.stops().stream().allMatch(Stop::isCancelled));
    assertEquals(0, allCancel.activeHold());
  }
}
