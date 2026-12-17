package com.example.grocergo.data;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.model.MarketData.*;
import java.lang.reflect.Proxy;
import java.util.*;
import org.json.*;
import org.junit.Test;

public class InventoryProfileTest {
  SharedPreferences prefs() {
    Map<String, String> state = new HashMap<>();
    Object editor =
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class[] {SharedPreferences.Editor.class},
            (p, m, a) -> {
              if (m.getName().equals("putString")) state.put((String) a[0], (String) a[1]);
              if (m.getReturnType() == SharedPreferences.Editor.class) return p;
              return m.getReturnType() == boolean.class ? true : null;
            });
    return (SharedPreferences)
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class[] {SharedPreferences.class},
            (p, m, a) ->
                m.getName().equals("getString")
                    ? state.getOrDefault(a[0], (String) a[1])
                    : m.getName().equals("edit") ? editor : null);
  }

  private DemoStore seller(SharedPreferences p, String phone) {
    DemoStore s = new DemoStore(p);
    assertTrue(s.accounts().login(phone, "123456"));
    return s;
  }

  @Test
  public void tomorrowPriceDoesNotChangeTodayAndSurvivesReload() {
    SharedPreferences p = prefs();
    DemoStore s = seller(p, "0900000002");
    Listing item = s.sellerListings().get(0);
    int today = item.todayPrice();
    assertTrue(
        s.saveListingFull(
            item.id,
            item.name,
            today + 10000,
            item.department,
            item.unit,
            "",
            "",
            SaleDay.date(1),
            12000,
            1000));
    assertEquals(today, item.todayPrice());
    assertEquals(today + 10000, item.offer(SaleDay.date(1)).price);
    DemoStore restored = seller(p, "0900000002");
    assertEquals(today, restored.listing(item.id).todayPrice());
    assertEquals(today + 10000, restored.listing(item.id).offer(SaleDay.date(1)).price);
  }

  @Test
  public void tomorrowOnlyProductIsNotOfferedToday() {
    DemoStore s = seller(prefs(), "0900000002");
    assertTrue(
        s.saveListingFull(-1, "Món ngày mai", 35000, 0, "kg", "", "", SaleDay.date(1), 5000, 1000));
    assertFalse(s.marketCatalog().stream().anyMatch(p -> p.name.equals("Món ngày mai")));
  }

  @Test
  public void marketDateRollsOverAtVietnamMidnight() {
    long before = java.time.Instant.parse("2026-12-17T16:59:59Z").toEpochMilli();
    assertEquals("2026-12-17", SaleDay.date(before, 0));
    assertEquals("2026-12-18", SaleDay.date(before + 1000, 0));
  }

  @Test
  public void smallFishHasWholeSizesButNoPortions() throws Exception {
    DemoStore s = seller(prefs(), "0900000003");
    Listing fish = s.sellerListings().stream().filter(l -> l.productId == 4).findFirst().get();
    JSONObject config =
        new JSONObject()
            .put("kg", true)
            .put("large", false)
            .put("sizes", new JSONArray().put(0).put(800).put(0))
            .put("parts", new JSONArray().put(99000));
    assertTrue(s.configureFish(fish.id, SaleDay.date(0), config));
    assertTrue(
        s.sellerListings().stream()
            .anyMatch(
                l -> l.fishMode.equals("whole") && l.fishSize.equals("Vừa") && l.fishGrams == 800));
    assertFalse(s.marketCatalog().stream().anyMatch(p -> p.fishMode.equals("portion")));
  }

  @Test
  public void fishConfigurationRejectsNoSaleModes() throws Exception {
    DemoStore s = seller(prefs(), "0900000003");
    Listing fish = s.sellerListings().stream().filter(l -> l.productId == 4).findFirst().get();
    assertFalse(
        s.configureFish(
            fish.id,
            SaleDay.date(0),
            new JSONObject()
                .put("kg", false)
                .put("large", true)
                .put("sizes", new JSONArray())
                .put("parts", new JSONArray().put(0))));
  }

  @Test
  public void productSnapshotsKeepPackagingAndPrices() throws Exception {
    Product product =
        new Product(
            500,
            "Sản phẩm",
            5,
            0,
            52000,
            1,
            "chai",
            "Sạp",
            "VN",
            "Khô",
            "",
            new String[] {"Để nguyên"},
            new int[] {0});
    product.brand = "Thương hiệu thử";
    product.packSize = "500 ml";
    Line line = new Line(product, 0, 2, "", 52000);
    Product restored =
        DemoOrderJson.readLines(DemoOrderJson.writeLines(Arrays.asList(line))).get(0).product();
    assertEquals(52000, restored.price);
    assertEquals("Thương hiệu thử", restored.brand);
    assertEquals("500 ml", restored.packSize);
  }

  @Test
  public void profileValidationRejectsFutureDateAndInvalidEmail() {
    assertTrue(
        DemoAccounts.validProfile(
            new String[] {"Khách", "customer@example.com", "2000-12-18", "Khác", ""}));
    assertFalse(
        DemoAccounts.validProfile(new String[] {"Khách", "customer@", "2000-12-18", "Khác", ""}));
    assertFalse(DemoAccounts.validProfile(new String[] {"Khách", "", "2999-01-01", "Nam", ""}));
    assertFalse(DemoAccounts.validProfile(new String[] {"Khách", "", "2000-02-31", "Nam", ""}));
  }
}
