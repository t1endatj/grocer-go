package com.example.grocergo;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.data.*;
import com.example.grocergo.model.MarketData.*;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;

/** Regressions for overlapping, closed and newly created delivery areas (#50). */
public class DeliveryCoverageTest {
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

  private AdminStore.Area area(
      String name, boolean active, int fresh, int dry, GeoPoint center, String start, String end) {
    return new AdminStore.Area(name, fresh, dry, "06:00", start, end, active, center);
  }

  @Test
  public void closedNearestAreaDoesNotHideOpenCoverage() {
    DemoStore s = new DemoStore(preferences());
    GeoPoint point = s.address().point;
    s.admin().areas.clear();
    s.admin().areas.add(area("Closed", false, 4, 8, point, "08:00", "09:00"));
    s.admin()
        .areas
        .add(area("Open", true, 4, 8, new GeoPoint(point.lat + .01, point.lon), "10:00", "11:00"));
    assertTrue(s.hasDeliveryCoverage());
    assertFalse(s.marketCatalog().isEmpty());
    assertTrue(s.deliverySlots().stream().noneMatch(x -> x.label.contains("08:00")));
  }

  @Test
  public void dryOnlyCoverageKeepsDryGoodsAndItsSlots() {
    DemoStore s = new DemoStore(preferences());
    GeoPoint point = s.address().point;
    s.admin().areas.clear();
    s.admin()
        .areas
        .add(
            area(
                "New area",
                true,
                1,
                8,
                new GeoPoint(point.lat + .045, point.lon),
                "12:00",
                "13:00"));
    assertTrue(s.hasDeliveryCoverage());
    assertFalse(s.marketCatalog().isEmpty());
    for (Product p : s.marketCatalog())
      assertTrue(com.example.grocergo.model.MarketData.isDryDepartment(p.department));
    assertFalse(s.deliverySlots().isEmpty());
  }

  @Test
  public void outsideAllOpenAreasHasNoProductsOrSlots() {
    DemoStore s = new DemoStore(preferences());
    s.admin().areas.clear();
    s.admin().areas.add(area("Closed", false, 1, 2, new GeoPoint(20, 105), "08:00", "09:00"));
    assertFalse(s.hasDeliveryCoverage());
    assertTrue(s.marketCatalog().isEmpty());
    assertTrue(s.deliverySlots().isEmpty());
  }

  @Test
  public void f1_dryGoodsIgnoreRadiusWhileFreshKeepsRadiusAndSelectsNearestDryShop() {
    DemoStore s = new DemoStore(preferences());
    // Chọn địa chỉ cách Bách Hóa Xanh Thảo Điền (10.803, 106.734) ~10 km và cách S01 (~10 km)
    // Với R tươi = 4 km: đồ tươi không hiện, đồ khô vẫn hiện và đặt được với phí ship theo km thực tế.
    GeoPoint farCustomer = new GeoPoint(10.893, 106.734); // ~10.0 km north of 10.803, 106.734
    s.saveDeliveryAddress(-1, "Cách siêu thị 10 km", "Thủ Đức", farCustomer);
    assertTrue(s.hasDeliveryCoverage());

    List<Product> catalog = s.marketCatalog();
    assertFalse(catalog.isEmpty());
    for (Product p : catalog) {
      assertTrue(com.example.grocergo.model.MarketData.isDryDepartment(p.department));
    }

    // Đặt Mì gói (10007): có 2 cửa hàng khô cùng còn hàng là S09 (Bách Hóa Xanh Thảo Điền, 10.803,106.734)
    // và S04 (Tiệm Gạo Hương Đồng, 10.784,106.743). S09 gần farCustomer hơn S04.
    Product noodles = s.marketProduct(10007);
    assertNotNull(noodles);
    assertTrue(noodles.price > 0);
    assertTrue(s.add(10007, 2, ""));
    s.wallet().topUp(500000);
    s.chooseDelivery(DeliveryWindows.day(System.currentTimeMillis(), 1), "19:00 – 21:00");
    Order order = s.placeOrder();
    assertNotNull(order);
    assertEquals("Bách Hóa Xanh Thảo Điền", order.assignedShop(0));
    Quote quote = order.currentQuote();
    assertTrue(quote.delivery > FeePolicy.DEFAULT.base);
    assertTrue(quote.estimatedMinutes() >= 30); // ~13.0 km (130 tenths * 3 / 10 + 5 = 44 min)

    // Nếu chuyển địa chỉ về gần Tiệm Gạo Hương Đồng hơn (10.784, 106.743), chọn Tiệm Gạo Hương Đồng
    DemoStore s2 = new DemoStore(preferences());
    s2.saveDeliveryAddress(-1, "Gần Hương Đồng", "An Khánh", new GeoPoint(10.783, 106.743));
    Product noodles2 = s2.marketProduct(10007);
    assertNotNull(noodles2);
    assertTrue(s2.add(10007, 1, ""));
    s2.wallet().topUp(500000);
    s2.chooseDelivery(DeliveryWindows.day(System.currentTimeMillis(), 1), "19:00 – 21:00");
    Order order2 = s2.placeOrder();
    assertNotNull(order2);
    assertEquals("Tiệm Gạo Hương Đồng", order2.assignedShop(0));
  }
}
