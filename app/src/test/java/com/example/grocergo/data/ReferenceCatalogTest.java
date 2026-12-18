package com.example.grocergo.data;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.model.MarketData.*;
import java.util.*;
import org.junit.Test;

public class ReferenceCatalogTest {
  @Test
  public void upgradeHasExactPackIdentityAndKeepsMeatFishUntouched() {
    List<Listing> listings = DemoOffers.seed();
    Map<Integer, String> meat = new HashMap<>();
    for (Listing item : listings) if (item.department == 1) meat.put(item.id, fingerprint(item));
    ReferenceCatalog.upgradeDefaults(listings);
    Set<Integer> upgraded = new HashSet<>();
    for (Listing item : listings) {
      if (meat.containsKey(item.id)) assertEquals(meat.get(item.id), fingerprint(item));
      ReferenceCatalog.Entry entry = ReferenceCatalog.find(item);
      if (entry == null) continue;
      upgraded.add(entry.id);
      assertFalse(item.brand.isEmpty());
      assertFalse(item.packSize.isEmpty());
      Product product = DemoOffers.snapshot(item, "Sạp", item.price);
      assertEquals(item.name, product.name);
      assertEquals(item.unit, product.unit);
      assertEquals(entry.photo(), product.photo);
      assertEquals(entry.source, product.infoSource);
      assertEquals(item.price, product.estimatedTotal(1));
    }
    assertEquals(
        new HashSet<>(Arrays.asList(6, 10007, 10008, 10009, 10010, 10011, 10012, 10013)), upgraded);
  }

  @Test
  public void editedMerchantsAndExistingOrderSnapshotsStayUnchanged() {
    Listing custom = new Listing(6, 6, "S04", 3, "Gạo thơm", 41000, 2, "gói", true);
    custom.brand = "Gạo của sạp";
    custom.photo = "https://example.com/own.jpg";
    Listing dated = new Listing(105, 6, "S08", 3, "Gạo thơm", 42000, 2, "gói", true);
    dated.days.put(SaleDay.date(0), new Listing.DailyStock(42000, true, 10, 1, 41000, 1));
    Listing untouched = new Listing(106, 6, "S04", 3, "Gạo thơm", 32000, 2, "gói", true);
    Product historical = DemoOffers.snapshot(untouched, "Sạp cũ", 32000);
    ReferenceCatalog.upgradeDefaults(Arrays.asList(custom, dated, untouched));
    assertEquals("Gạo của sạp", custom.brand);
    assertEquals(41000, custom.price);
    assertEquals("Gạo thơm", dated.name);
    assertEquals(42000, dated.todayPrice());
    assertEquals("Gạo thơm", historical.name);
    assertEquals(32000, historical.price);
    assertEquals("Gạo thơm ST25 Neptune 5 kg", untouched.name);
  }

  @Test
  public void driverAvatarSurvivesReloadAndOtherDriverCannotSeeIt() {
    SharedPreferences prefs = new InventoryProfileTest().prefs();
    DemoStore one = new DemoStore(prefs);
    assertTrue(one.accounts().login("0900000007", "123456"));
    String[] original = one.driverFullProfile();
    assertEquals(4, original.length);
    original[3] = "https://example.com/private-avatar.jpg";
    one.saveDriverProfile(original);
    DemoStore reload = new DemoStore(prefs);
    assertTrue(reload.accounts().login("0900000007", "123456"));
    assertArrayEquals(original, reload.driverFullProfile());
    assertTrue(reload.accounts().login("0900000008", "123456"));
    assertEquals("", reload.driverFullProfile()[3]);
  }

  @Test
  public void everyReferenceStallUsesADifferentPhoto() {
    Set<String> photos = new HashSet<>();
    for (int i = 1; i <= 8; i++) {
      ReferenceShops.Entry shop = ReferenceShops.find(String.format("S%02d", i));
      assertNotNull(shop);
      assertTrue(photos.add(shop.asset));
      assertTrue(shop.source.startsWith("https://commons.wikimedia.org/"));
    }
    assertNull(ReferenceShops.find("NEW_SHOP"));
  }

  @Test
  public void sellerCoverOverridesReferenceStallPhoto() {
    DemoStore store = new DemoStore(new InventoryProfileTest().prefs());
    assertTrue(store.accounts().login("0900000002", "123456"));
    String[] profile = store.sellerFullProfile();
    profile[8] = "https://example.com/merchant-cover.jpg";
    store.saveSellerProfile(profile);
    DemoStore.ShopStock shop =
        store.marketStockByShop().stream().filter(x -> x.name.equals(profile[0])).findFirst().get();
    assertEquals(profile[8], shop.photo);
    assertFalse(shop.reference);
    assertEquals("", shop.source);
  }

  private String fingerprint(Listing i) {
    return i.name
        + "|"
        + i.price
        + "|"
        + i.unit
        + "|"
        + i.brand
        + "|"
        + i.packSize
        + "|"
        + i.photo
        + "|"
        + i.department;
  }
}
