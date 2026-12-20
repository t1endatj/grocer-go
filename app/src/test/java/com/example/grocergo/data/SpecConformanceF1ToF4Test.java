package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.ui.driver.DriverScreens;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;

public class SpecConformanceF1ToF4Test {
  private SharedPreferences preferences() {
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
    return (SharedPreferences)
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class[] {SharedPreferences.class},
            (p, m, a) -> {
              if (m.getName().equals("getString")) return saved.getOrDefault(a[0], (String) a[1]);
              if (m.getName().equals("edit")) return editor;
              return null;
            });
  }

  @Test
  public void f2_driverProfileShowsNoReviewsThenSingleAndMultipleRatings() {
    DemoStore s = new DemoStore(preferences());
    // Đăng nhập tài xế T01 (Nguyễn Minh An - 0900000007)
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertEquals(0, s.orders().driverReviewCount());
    assertEquals(0.0, s.orders().driverRating(), 0.0001);
    assertEquals(
        "Chưa có đánh giá",
        DriverScreens.formatRatingSummary(
            s.orders().driverRating(), s.orders().driverReviewCount()));

    // Tạo 2 đơn đã giao cho tài xế hiện tại (Nguyễn Minh An)
    Product veg = new Product(1, "Dưa leo", PRODUCE, 0, 20000, 1000, "kg", "Sạp Rau Cô Lan", "", "", "", new String[]{"Để nguyên"}, new int[]{0});
    Order o1 = new Order(9001, Collections.singletonList(new Line(veg, 0, 1, "", 20000)), s.address(), 0, 0, 0, FeePolicy.DEFAULT);
    o1.dispatch();
    o1.claimed = true;
    o1.dispatchDriver = "Nguyễn Minh An";
    o1.dispatchDriverId = "T01";
    o1.delivered = true;
    s.orders().add(o1);
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.orders().submitReview(o1, new int[]{5, 5}, new String[]{"Tốt", "Tốt"}));
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertEquals(1, s.orders().driverReviewCount());
    assertEquals(5.0, s.orders().driverRating(), 0.0001);
    assertEquals(
        "★ 5.0 / 5 · 1 lượt",
        DriverScreens.formatRatingSummary(
            s.orders().driverRating(), s.orders().driverReviewCount()));

    Order o2 = new Order(9002, Collections.singletonList(new Line(veg, 0, 1, "", 20000)), s.address(), 0, 0, 0, FeePolicy.DEFAULT);
    o2.dispatch();
    o2.claimed = true;
    o2.dispatchDriver = "Nguyễn Minh An";
    o2.dispatchDriverId = "T01";
    o2.delivered = true;
    s.orders().add(o2);
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.orders().submitReview(o2, new int[]{4, 5}, new String[]{"Ổn", "Tốt"}));
    assertTrue(s.accounts().login("0900000007", "123456"));

    assertEquals(2, s.orders().driverReviewCount());
    assertEquals(4.5, s.orders().driverRating(), 0.0001);
    assertEquals(
        "★ 4.5 / 5 · 2 lượt",
        DriverScreens.formatRatingSummary(
            s.orders().driverRating(), s.orders().driverReviewCount()));
  }

  private static long timeAt(int hour, int minute) {
    Calendar cal = Calendar.getInstance(DeliveryWindows.ZONE);
    cal.set(2026, Calendar.DECEMBER, 20, hour, minute, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  @Test
  public void f3_defaultFreshSlotsAndDrySlotsBoundaries() {
    DemoStore s = new DemoStore(preferences());
    List<DeliveryWindows.Slot> freshSlots = DeliveryWindows.slots(true, s.admin().areas);
    assertEquals(2, freshSlots.size());
    assertEquals("08:30 – 10:00", freshSlots.get(0).label);
    assertEquals("10:30 – 12:00", freshSlots.get(1).label);

    long day = DeliveryWindows.day(timeAt(7, 0), 0);
    assertTrue(freshSlots.get(0).available(day, timeAt(7, 30)));
    assertFalse(freshSlots.get(0).available(day, timeAt(7, 31)));
    assertTrue(freshSlots.get(1).available(day, timeAt(8, 30)));
    assertFalse(freshSlots.get(1).available(day, timeAt(8, 31)));

    List<DeliveryWindows.Slot> drySlots = DeliveryWindows.slots(false, s.admin().areas);
    assertEquals(6, drySlots.size());
    assertEquals("09:00 – 11:00", drySlots.get(0).label);
    assertEquals("19:00 – 21:00", drySlots.get(5).label);
    assertTrue(drySlots.get(0).available(day, timeAt(8, 0)));
    assertFalse(drySlots.get(0).available(day, timeAt(8, 1)));
  }

  @Test
  public void f4_initialDispatchAllows120PercentWhileReassignmentEnforces115Percent() {
    DemoStore s = new DemoStore(preferences());
    // Product 1 (Dưa leo, đơn vị kg): S01 (Sạp Rau Cô Lan) và S05 (Sạp Rau Cô Mai, duyệt S05)
    assertTrue(s.accounts().login("0900000001", "123456"));
    s.admin().partner("S05").status = AdminStore.PartnerStatus.APPROVED;

    // Đặt địa chỉ khách gần S05 (10.808, 106.736) hơn S01 (10.808, 106.730)
    assertTrue(s.accounts().login("0900000000", "123456"));
    s.saveDeliveryAddress(-1, "Gần S05", "Thảo Điền", new GeoPoint(10.808, 106.735));

    // Bước 1: S01 = 80.000đ/kg, S05 = 120.000đ/kg -> giá ước tính TB = 100.000đ/kg.
    // S05 = 120% và gần khách nhất -> phân đơn ban đầu chọn Sạp Rau Cô Mai (S05).
    assertTrue(s.accounts().login("0900000002", "123456"));
    Listing s01 = null;
    for (Listing l : s.sellerListings()) if (l.productId == 1) s01 = l;
    assertNotNull(s01);
    assertTrue(s.saveDailyListing(s01, SaleDay.date(0), 80000, true, 10, 2));

    assertTrue(s.accounts().login("0900000006", "123456"));
    Listing s05 = null;
    for (Listing l : s.sellerListings()) if (l.productId == 1) s05 = l;
    assertNotNull(s05);
    assertTrue(s.saveDailyListing(s05, SaleDay.date(0), 120000, true, 10, 2));

    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.add(1, 1, ""));
    assertEquals("Sạp Rau Cô Mai", s.checkoutPreview().assignedShop(0));

    // Phân đơn ban đầu: S01 = 78.000đ/kg, S05 = 122.000đ/kg -> TB = 100.000đ/kg.
    // S05 = 122% (> 120%) -> bị loại, hệ thống chọn Sạp Rau Cô Lan (S01).
    assertTrue(s.accounts().login("0900000002", "123456"));
    assertTrue(s.saveDailyListing(s01, SaleDay.date(0), 78000, true, 10, 2));
    assertTrue(s.accounts().login("0900000006", "123456"));
    assertTrue(s.saveDailyListing(s05, SaleDay.date(0), 122000, true, 10, 2));
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertEquals("Sạp Rau Cô Lan", s.checkoutPreview().assignedShop(0));

    // Bước 2: Chuyển sạp khi hết hàng với 500g @ 100.000đ/kg (tạm giữ dòng = 57.500đ):
    // Bật lại S01 = 100.000đ/kg, S05 = 120.000đ/kg (60.000đ/500g > 57.500đ) -> S05 bị loại khi chuyển sạp
    assertTrue(s.accounts().login("0900000002", "123456"));
    assertTrue(s.saveDailyListing(s01, SaleDay.date(0), 100000, true, 10, 2));
    assertTrue(s.accounts().login("0900000006", "123456"));
    assertTrue(s.saveDailyListing(s05, SaleDay.date(0), 120000, true, 10, 2));
    Product cucumberAt100k = new Product(1, "Dưa leo", PRODUCE, 0, 100000, 1000, "kg", "Sạp Rau Cô Lan", "", "", "", new String[]{"Để nguyên"}, new int[]{0});

    Order reassign500g =
        new Order(
            9101,
            Collections.singletonList(new Line(cucumberAt100k, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    reassign500g.dispatch();
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.reportOutOfStock(reassign500g, 0, 0);
    // S05 thành tiền 60.000đ (> 57.500đ) phải bị loại khi chuyển sạp
    assertTrue(reassign500g.isCancelledLine(0));

    // Nếu S05 = 121.000đ/kg (thành tiền 60.500đ > 57.500đ) cũng bị loại khi chuyển sạp
    assertTrue(s.accounts().login("0900000006", "123456"));
    assertTrue(s.saveDailyListing(s05, SaleDay.date(0), 121000, true, 10, 2));
    Order reassign60500 =
        new Order(
            9102,
            Collections.singletonList(new Line(cucumberAt100k, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    reassign60500.dispatch();
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.reportOutOfStock(reassign60500, 0, 0);
    assertTrue(reassign60500.isCancelledLine(0));

    // Nếu S05 = 100.000đ/kg (thành tiền 50.000đ <= 57.500đ) được chấp nhận khi chuyển sạp
    assertTrue(s.accounts().login("0900000006", "123456"));
    assertTrue(s.saveDailyListing(s05, SaleDay.date(0), 100000, true, 10, 2));
    Order reassign50000 =
        new Order(
            9103,
            Collections.singletonList(new Line(cucumberAt100k, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    reassign50000.dispatch();
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.reportOutOfStock(reassign50000, 0, 0);
    assertFalse(reassign50000.isCancelledLine(0));
    assertEquals("Sạp Rau Cô Mai", reassign50000.assignedShop(0));
  }
}
