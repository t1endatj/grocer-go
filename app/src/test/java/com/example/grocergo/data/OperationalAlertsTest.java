package com.example.grocergo.data;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.model.MarketData.*;
import java.util.*;
import org.junit.Test;

public class OperationalAlertsTest {
  @Test
  public void pricesUseComparableOffersAndSeasonThreshold() {
    AdminStore admin = new AdminStore(new InventoryProfileTest().prefs());
    admin.areas.clear();
    admin.areas.add(
        new AdminStore.Area(
            "Test",
            100,
            100,
            "07:00",
            "08:00",
            "09:00",
            true,
            com.example.grocergo.model.MarketData.THAO_DIEN));
    List<Listing> items =
        Arrays.asList(
            new Listing(901, 900, "S01", 1, "Rau", 14000, 0, "kg", true),
            new Listing(902, 900, "S02", 1, "Rau", 10000, 0, "kg", true));
    OperationalAlerts.refresh(admin, items, Collections.emptyList(), Collections.emptyMap(), 1000);
    assertEquals(1, admin.alerts.size());
    assertEquals(17, admin.alerts.get(0).variance);
    admin.highVariance = true;
    OperationalAlerts.refresh(admin, items, Collections.emptyList(), Collections.emptyMap(), 2000);
    assertTrue(admin.alerts.isEmpty());
    admin.highVariance = false;
    items.get(1).packSize = "500 g";
    OperationalAlerts.refresh(admin, items, Collections.emptyList(), Collections.emptyMap(), 3000);
    assertTrue(admin.alerts.isEmpty());
  }

  @Test
  public void duplicateBytesAcrossUrlsGenerateReviewablePersistentEvidence() {
    SharedPreferences prefs = new InventoryProfileTest().prefs();
    DemoStore store = new DemoStore(prefs);
    Product product =
        new Product(
            900,
            "Rau thử",
            1,
            0,
            20000,
            1,
            "kg",
            "Sạp thử",
            "VN",
            "Mát",
            "",
            new String[] {"Để nguyên"},
            new int[] {0});
    List<Order> orders = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      Order order =
          new Order(
              2100 + i,
              Arrays.asList(new Line(product, 0, 1000, "", 20000)),
              store.address(),
              0,
              0,
              0,
              FeePolicy.DEFAULT);
      order.photos().addScalePhotos(0, Arrays.asList("https://example.com/photo" + i));
      orders.add(order);
    }
    Map<String, String> hashes = new HashMap<>();
    hashes.put("https://example.com/photo0", "same-bytes");
    hashes.put("https://example.com/photo1", "same-bytes");
    OperationalAlerts.refresh(store.admin(), Collections.emptyList(), orders, hashes, 1000);
    assertEquals(1, store.admin().alerts.size());
    AdminStore.Alert alert = store.admin().alerts.get(0);
    assertEquals(2, alert.photos.size());
    assertTrue(alert.evidence.contains("2100"));
    alert.reviewed = true;
    alert.reviewedAt = 1500;
    alert.reviewNote = "Đã đối chiếu";
    store.admin().save();
    AdminStore restored = new AdminStore(prefs);
    OperationalAlerts.refresh(restored, Collections.emptyList(), orders, hashes, 2000);
    assertEquals(1000, restored.alerts.get(0).createdAt);
    assertTrue(restored.alerts.get(0).reviewed);
    assertEquals("Đã đối chiếu", restored.alerts.get(0).reviewNote);
    hashes.put("https://example.com/photo1", "different-bytes");
    OperationalAlerts.refresh(restored, Collections.emptyList(), orders, hashes, 3000);
    assertEquals(1, restored.alerts.size()); // Reviewed evidence remains in history.
  }

  @Test
  public void emptyServerHistoryDoesNotRecreateSampleOrder() {
    SharedPreferences prefs = new InventoryProfileTest().prefs();
    DemoStore store = new DemoStore(prefs);
    store.orders().removeDemoSeed();
    store.save();
    DemoStore restored = new DemoStore(prefs);
    assertTrue(restored.orders().history().isEmpty());
    assertNull(restored.orders().find(1000));
    assertEquals(1000, restored.orders().latestNumber());
    assertTrue(restored.admin().alerts.isEmpty());
  }
}
