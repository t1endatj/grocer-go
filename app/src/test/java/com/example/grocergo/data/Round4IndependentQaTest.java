package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.service.Money;
import com.example.grocergo.service.SettlementService;
import com.example.grocergo.service.ShippingCalculator;
import com.example.grocergo.service.SubOrderService;
import com.example.grocergo.service.WalletComplaintService;
import com.example.grocergo.ui.auth.AuthScreens;
import java.lang.reflect.Proxy;
import java.util.*;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

/**
 * Independent Round 4 QA Regression Suite (no production code modified).
 * Verifies R3-BUG-03..08 (local layer), full Part C regressions with exact boundary numbers,
 * and Part D stage-by-stage cancel & wallet probes.
 */
public class Round4IndependentQaTest {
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

  private Product weightProduct(int id, String name, int dept, String shop, int pricePerKg) {
    return new Product(
        id,
        name,
        dept,
        0,
        pricePerKg,
        1000,
        shop,
        "VN",
        "Mát",
        "",
        new String[] {"Để nguyên"},
        new int[] {0});
  }

  private Product unitProduct(int id, String name, int dept, String shop, int price) {
    return new Product(
        id,
        name,
        dept,
        0,
        price,
        1,
        shop,
        "VN",
        "Khô",
        "",
        new String[] {"Để nguyên"},
        new int[] {0});
  }

  private long vnTime(int year, int month, int day, int hour, int minute) {
    Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    cal.set(year, month - 1, day, hour, minute, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  private void setSellerDailyPrice(DemoStore s, String phone, int productId, int price) {
    assertTrue(s.accounts().login(phone, "123456"));
    Listing found = null;
    for (Listing l : s.sellerListings()) if (l.productId == productId) found = l;
    assertNotNull("Missing listing for productId=" + productId + " on " + phone, found);
    assertTrue(s.saveDailyListing(found, SaleDay.date(0), price, true, 100, 1));
  }

  // ==================== PART A: R3-BUG-03..08 (LOCAL LAYER) ====================

  @Test
  public void r3Bug03_localStillAllowsSellerReportOutOfStockOnPlacedOrder() {
    DemoStore s = store();
    s.orders().removeDemoSeed();
    Order o =
        new Order(
            5003,
            Collections.singletonList(
                new Line(unitProduct(901, "Rau", PRODUCE, "Sạp Rau Cô Lan", 20000), 0, 1, "", 20000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    o.customerPhone = "0900000000";
    o.walletCharged = true;
    s.orders().add(o);
    // Still PLACED (dispatchStarted == false)
    assertEquals(Stage.PLACED, o.stage());
    // BUG STILL PRESENT: canReportStock is true while PLACED and seller cancels the PLACED order!
    assertTrue("R3-BUG-03 unfixed: canReportStock returns true on PLACED", o.canReportStock(0, 0));
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.reportOutOfStock(o, 0, 0);
    assertEquals("R3-BUG-03 unfixed: PLACED order moved to CANCELLED", Stage.CANCELLED, o.stage());
  }

  @Test
  public void r4New01_localAttachPhotosScaleOnlyAllowedWhenStopAccepted() throws Exception {
    DemoStore s = store();
    s.orders().removeDemoSeed();
    Order o =
        new Order(
            5004,
            Collections.singletonList(
                new Line(weightProduct(902, "Cá", MEAT, "Sạp Rau Cô Lan", 100000), 0, 500, "", 100000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    o.customerPhone = "0900000000";
    o.walletCharged = true;
    o.dispatch();
    s.orders().add(o);
    assertTrue(s.accounts().login("0900000002", "123456"));

    // PENDING stop: attachPhotos(SCALE) must be rejected without mutating order JSON
    String beforePending = DemoOrderJson.writeOrder(o).toString();
    assertTrue(
        s.orders()
            .attachPhotos(o, ImageCategory.SCALE, 0, Collections.singletonList("/tmp/pend.jpg"), true)
            .isEmpty());
    assertEquals("", o.scalePhoto(0));
    assertEquals(beforePending, DemoOrderJson.writeOrder(o).toString());

    // ACCEPTED stop: attachPhotos(SCALE) succeeds
    s.orders().acceptStop(o, 0);
    s.orders().updateWeight(o, 0, 0, 500);
    s.orders().updateActualPrice(o, 0, 0, 50000);
    s.orders().attachPhotos(o, ImageCategory.SCALE, 0, Collections.singletonList("/tmp/accepted.jpg"), true);
    assertEquals("/tmp/accepted.jpg", o.scalePhoto(0));
    assertTrue(s.orders().prepareStop(o, 0));
    assertEquals(StopState.READY, o.stops().get(0).state());

    // READY stop: attachPhotos(SCALE) must be rejected and JSON must stay identical
    String beforeReady = DemoOrderJson.writeOrder(o).toString();
    assertTrue(
        s.orders()
            .attachPhotos(o, ImageCategory.SCALE, 0, Collections.singletonList("/tmp/tampered.jpg"), true)
            .isEmpty());
    assertEquals("/tmp/accepted.jpg", o.scalePhoto(0));
    assertEquals(beforeReady, DemoOrderJson.writeOrder(o).toString());

    // DELIVERED (PICKED stop): attachPhotos(SCALE) must also be rejected and JSON identical
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertTrue(s.orders().claimTrip(o));
    s.orders().pickupStop(o, 0);
    o.photos.replaceHandoverPhotos(Collections.singletonList("/tmp/handover.jpg"));
    s.orders().finishTrip(o);
    assertTrue(o.isDelivered());
    assertTrue(s.accounts().login("0900000002", "123456"));
    String beforeDelivered = DemoOrderJson.writeOrder(o).toString();
    assertTrue(
        s.orders()
            .attachPhotos(
                o, ImageCategory.SCALE, 0, Collections.singletonList("/tmp/after_delivery.jpg"), true)
            .isEmpty());
    assertEquals("/tmp/accepted.jpg", o.scalePhoto(0));
    assertEquals(beforeDelivered, DemoOrderJson.writeOrder(o).toString());
  }

  @Test
  public void r3Bug05_reassignment500gAnd1kg_100vs120vs121Percent() {
    DemoStore s = store();
    s.orders().removeDemoSeed();

    // Case 1: 500g at 100.000/kg -> lineHold = 57.500
    // 100% (100k/kg -> 50.000) accepted
    setSellerDailyPrice(s, "0900000003", 4, 100000);
    setSellerDailyPrice(s, "0900000011", 4, 100000);
    Product fish = weightProduct(4, "Cá chẽm tươi", MEAT, "Sạp Cá Anh Tư", 100000);
    Order o100 =
        new Order(
            5005,
            Collections.singletonList(new Line(fish, 0, 500, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    o100.dispatch();
    assertEquals(57500, o100.lineHold(0));
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(o100, 0, 0);
    assertFalse("100% (50k <= 57.5k) should be reassigned", o100.isCancelledLine(0));
    assertEquals("Sạp Cá Chú Sáu", o100.assignedShop(0));

    // 120% (120k/kg -> 60.000) rejected because 60.000 > 57.500
    setSellerDailyPrice(s, "0900000011", 4, 120000);
    Order o120 =
        new Order(
            5006,
            Collections.singletonList(new Line(fish, 0, 500, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    o120.dispatch();
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(o120, 0, 0);
    assertTrue("120% (60k > 57.5k) rejected so line cancelled", o120.isCancelledLine(0));

    // 121% (121k/kg -> 60.500) rejected
    setSellerDailyPrice(s, "0900000011", 4, 121000);
    Order o121 =
        new Order(
            5007,
            Collections.singletonList(new Line(fish, 0, 500, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    o121.dispatch();
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(o121, 0, 0);
    assertTrue("121% rejected", o121.isCancelledLine(0));

    // Case 2: 1 kg at 100.000/kg -> lineHold = 115.000; replacement at 120.000 rejected, no canReady() hang
    setSellerDailyPrice(s, "0900000011", 4, 120000);
    Order o1kg =
        new Order(
            5008,
            Collections.singletonList(new Line(fish, 0, 1000, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    o1kg.dispatch();
    assertEquals(115000, o1kg.lineHold(0));
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(o1kg, 0, 0);
    assertTrue("1kg 120k > 115k hold -> cancelled, no hang", o1kg.isCancelledLine(0));
    assertEquals(Stage.CANCELLED, o1kg.stage());
  }

  @Test
  public void r3Bug06_holdAmountNotPersistedAndLegacyOrderRecomputes() throws Exception {
    Order fresh =
        new Order(
            5009,
            Collections.singletonList(
                new Line(weightProduct(903, "Thịt", MEAT, "Sạp A", 100000), 0, 1000, "", 100000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    assertEquals(130000, fresh.hold());
    JSONObject json = DemoOrderJson.writeOrder(fresh);
    // BUG STILL PRESENT: no persisted "holdAmount" field in serialized JSON!
    assertFalse("R3-BUG-06 unfixed: holdAmount not persisted in DemoOrderJson", json.has("holdAmount"));
    Order reloaded = DemoOrderJson.readOrder(json);
    assertEquals(130000, reloaded.hold());

    // Legacy order created under old formula (hold was 132.250): if actual total = 131.000 (116k + 15k ship),
    // reloading recomputes hold()=130.000 dynamically, breaking legacy order with exceedsHold() == true.
    json.put("holdAmount", 132250); // ignored by readOrder()
    Order legacyReloaded = DemoOrderJson.readOrder(json);
    assertEquals("R3-BUG-06 unfixed: legacy holdAmount ignored, recomputed to 130000", 130000, legacyReloaded.hold());
    legacyReloaded.actualPrices[0] = 116000;
    assertTrue(legacyReloaded.exceedsHold());
  }

  @Test
  public void r3Bug07_twoLines1001DongShortfallAndAllExactReferenceNumbers() {
    // Part 1: 2 lines of 1.001đ -> each lineHold = ceil(1001 * 1.15) = 1.152
    // BUG STILL PRESENT: hold() uses ceil(2002*1.15) = 2.303 instead of 1.152 + 1.152 = 2.304 -> 1đ shortfall!
    Order o1001 =
        new Order(
            5010,
            Arrays.asList(
                new Line(unitProduct(910, "A", DRY_GOODS, "Sạp A", 1001), 0, 1, "", 1001),
                new Line(unitProduct(911, "B", DRY_GOODS, "Sạp A", 1001), 0, 1, "", 1001)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    assertEquals(1152, o1001.lineHold(0));
    assertEquals(1152, o1001.lineHold(1));
    assertEquals(15000 + 2303, o1001.hold());
    o1001.dispatch();
    o1001.reportStock(0, 0, "", 0, null);
    assertEquals(1152, o1001.cancelledLinesHold());
    // Active goods hold is 1151 instead of 1152 (1đ off!)
    assertEquals("R3-BUG-07 unfixed: remaining hold is 16151 (1151 goods), 1đ short of 16152", 15000 + 1151, o1001.activeHold());

    // Part 2: Reference numbers still hold:
    // 130.000 (100k + 15k ship)
    assertEquals(130000, Money.holdTotal(100000, 15000));
    // 156.000 (120k + 18k ship)
    assertEquals(156000, Money.holdTotal(120000, 18000));

    // Wallet 600.000 -> hold 130.000 -> 470.000 -> actual 105k + 15k = 120k (refund 10k) -> 480.000
    DemoStore s = store();
    s.orders().removeDemoSeed();
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.wallet().topUp(100000));
    assertEquals(600000, s.wallet().balance());

    Order oRef =
        new Order(
            5011,
            Collections.singletonList(
                new Line(weightProduct(912, "Thịt", MEAT, "Sạp Rau Cô Lan", 100000), 0, 1000, "", 100000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    oRef.customerPhone = "0900000000";
    oRef.walletCharged = true;
    oRef.dispatch();
    s.orders().add(oRef);
    assertEquals(470000, s.wallet().balance());
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(oRef, 0);
    s.orders().updateWeight(oRef, 0, 0, 1050);
    s.orders().updateActualPrice(oRef, 0, 0, 105000);
    s.orders().attachPhotos(oRef, ImageCategory.SCALE, 0, Collections.singletonList("/s.jpg"), true);
    assertTrue(s.orders().prepareStop(oRef, 0));
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertTrue(s.orders().claimTrip(oRef));
    s.orders().pickupStop(oRef, 0);
    oRef.photos.replaceHandoverPhotos(Collections.singletonList("/h.jpg"));
    s.orders().finishTrip(oRef);
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertEquals(480000, s.wallet().balance());

    // Happy path: 100k + 18k ship -> hold 133.000 -> after delivery 482.000 (from 600.000)
    DemoStore s2 = store();
    s2.orders().removeDemoSeed();
    assertTrue(s2.accounts().login("0900000000", "123456"));
    assertTrue(s2.wallet().topUp(100000));
    Order oHappy =
        new Order(
            5012,
            Arrays.asList(
                new Line(unitProduct(913, "Món 1", PRODUCE, "Sạp Rau Cô Lan", 60000), 0, 1, "", 60000),
                new Line(unitProduct(914, "Món 2", MEAT, "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            new Address("Nhà", "18 Đường 12", 15, null),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    oHappy.customerPhone = "0900000000";
    oHappy.walletCharged = true;
    oHappy.dispatch();
    assertEquals(18000, oHappy.currentQuote().delivery);
    assertEquals(133000, oHappy.hold());
    s2.orders().add(oHappy);
    assertEquals(467000, s2.wallet().balance());
    int s0 = oHappy.stops().get(0).shop.equals("Sạp Rau Cô Lan") ? 0 : 1;
    int s1 = 1 - s0;
    assertTrue(s2.accounts().login("0900000002", "123456"));
    s2.orders().acceptStop(oHappy, s0);
    s2.orders().fillSampleMeasurements(oHappy, s0);
    s2.orders().attachPhotos(oHappy, ImageCategory.SCALE, oHappy.stops().get(s0).lineIndexes().get(0), Collections.singletonList("/a.jpg"), true);
    assertTrue(s2.orders().prepareStop(oHappy, s0));
    assertTrue(s2.accounts().login("0900000003", "123456"));
    s2.orders().acceptStop(oHappy, s1);
    s2.orders().fillSampleMeasurements(oHappy, s1);
    s2.orders().attachPhotos(oHappy, ImageCategory.SCALE, oHappy.stops().get(s1).lineIndexes().get(0), Collections.singletonList("/b.jpg"), true);
    assertTrue(s2.orders().prepareStop(oHappy, s1));
    assertTrue(s2.accounts().login("0900000007", "123456"));
    assertTrue(s2.orders().claimTrip(oHappy));
    s2.orders().pickupStop(oHappy, 0);
    s2.orders().pickupStop(oHappy, 1);
    oHappy.photos.replaceHandoverPhotos(Collections.singletonList("/h.jpg"));
    s2.orders().finishTrip(oHappy);
    assertTrue(s2.accounts().login("0900000000", "123456"));
    assertEquals(482000, s2.wallet().balance());

    // Cancel 80.000 item (2 stops -> 1 stop; 2.5km 2 stops = 20k ship -> 2.0km 1 stop = 15k ship) -> refunds 92.000 + 5.000 = 97.000
    Order oCan80 =
        new Order(
            5013,
            Arrays.asList(
                new Line(unitProduct(915, "Giữ", PRODUCE, "Sạp Rau Cô Lan", 50000), 0, 1, "", 50000),
                new Line(unitProduct(916, "Hủy", MEAT, "Sạp Cá Anh Tư", 80000), 0, 1, "", 80000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    oCan80.dispatch();
    assertEquals(20000, oCan80.currentQuote().delivery);
    int holdBefore = oCan80.hold();
    int stopCancel = oCan80.stops().get(0).shop.equals("Sạp Cá Anh Tư") ? 0 : 1;
    oCan80.reportStock(stopCancel, 1, "", 0, null);
    assertEquals(92000, oCan80.cancelledLinesHold());
    assertEquals(5000, oCan80.cancelledDeliveryRelease());
    assertEquals(holdBefore - 97000, oCan80.activeHold());
  }

  @Test
  public void r3Bug08_demoOtpStillHardcodedInDemoAccountsWithoutFlag() {
    assertFalse(AuthScreens.showDemoControls(false));
    assertEquals("", AuthScreens.sampleOtpForBuild(false));
    assertTrue(AuthScreens.showDemoControls(true));
    assertEquals("123456", AuthScreens.sampleOtpForBuild(true));
    // BUG STILL PRESENT: DemoAccounts.login accepts "123456" unconditionally (no DEMO_OTP_ENABLED flag)
    DemoStore s = store();
    assertTrue("R3-BUG-08 unfixed: DemoAccounts.login accepts 123456 unconditionally", s.accounts().login("0900000000", "123456"));
  }

  // ==================== PART C: FULL REGRESSIONS ====================

  @Test
  public void partC_bug01_allTimeAndDayBoundaries() {
    DemoStore s = store();
    long today = DeliveryWindows.day(vnTime(2026, 12, 19, 10, 0), 0);
    List<DeliveryWindows.Slot> dry = DeliveryWindows.slots(false, s.admin().areas);
    assertEquals(6, dry.size());
    assertTrue(dry.get(3).available(today, vnTime(2026, 12, 19, 14, 0)));
    assertFalse(dry.get(3).available(today, vnTime(2026, 12, 19, 14, 1)));
    assertFalse(dry.get(3).available(today, vnTime(2026, 12, 19, 14, 30)));
    assertFalse(dry.get(3).available(today, vnTime(2026, 12, 19, 14, 31)));
    assertTrue(dry.get(4).available(today, vnTime(2026, 12, 19, 14, 31)));

    List<DeliveryWindows.Slot> fresh = DeliveryWindows.slots(true, s.admin().areas);
    assertTrue(fresh.get(0).available(today, vnTime(2026, 12, 19, 7, 30)));
    assertFalse(fresh.get(0).available(today, vnTime(2026, 12, 19, 7, 31)));

    long plus2 = DeliveryWindows.day(today, 2);
    long plus3 = DeliveryWindows.day(today, 3);
    s.chooseDelivery(plus2, dry.get(3).label);
    assertEquals(plus2, s.deliveryDay(today));
    s.chooseDelivery(plus3, dry.get(3).label);
    assertEquals(today, s.deliveryDay(today));
  }

  @Test
  public void partC_bug03_lastItemCancelSetsReadyAtAndFullCancelRefundsShip() {
    DemoStore s = store();
    s.orders().removeDemoSeed();
    assertTrue(s.accounts().login("0900000000", "123456"));
    Order o =
        new Order(
            5020,
            Arrays.asList(
                new Line(unitProduct(920, "Món A", PRODUCE, "Sạp Rau Cô Lan", 30000), 0, 1, "", 30000),
                new Line(unitProduct(921, "Món B", MEAT, "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    o.customerPhone = "0900000000";
    o.walletCharged = true;
    o.dispatch();
    s.orders().add(o);

    int stopA = o.stops().get(0).shop.equals("Sạp Rau Cô Lan") ? 0 : 1;
    int stopB = 1 - stopA;
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(o, stopA);
    s.orders().fillSampleMeasurements(o, stopA);
    s.orders().attachPhotos(o, ImageCategory.SCALE, 0, Collections.singletonList("/a.jpg"), true);
    assertTrue(s.orders().prepareStop(o, stopA));
    assertEquals(0, o.readyAt);

    // Stop B cancels its last item -> stop B becomes CANCELLED, order becomes allReady & readyAt > 0
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(o, stopB, 1);
    assertTrue(o.allReady());
    assertTrue(o.readyAt > 0);
    assertEquals(1, o.activeStopCount());
    assertEquals(2, o.stops().size()); // cancelled stop retained

    // Full cancel case: 1-stop order cancelled -> full refund including ship
    Order oFull =
        new Order(
            5021,
            Collections.singletonList(
                new Line(unitProduct(922, "Món C", MEAT, "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    oFull.customerPhone = "0900000000";
    oFull.walletCharged = true;
    oFull.dispatch();
    s.orders().add(oFull);
    assertTrue(s.accounts().login("0900000000", "123456"));
    int balWithFullOrder = s.wallet().balance();
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(oFull, 0, 0);
    assertEquals(Stage.CANCELLED, oFull.stage());
    assertEquals(0, oFull.activeHold());
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertEquals(balWithFullOrder + oFull.hold(), s.wallet().balance());
  }

  @Test
  public void partC_bug05_weightToleranceAndPricesExact() {
    assertTrue(SubOrderService.isWithinWeightTolerance(500, 450));
    assertFalse(SubOrderService.isWithinWeightTolerance(500, 449));
    assertTrue(SubOrderService.isWithinWeightTolerance(500, 550));
    assertFalse(SubOrderService.isWithinWeightTolerance(500, 551));

    assertTrue(SubOrderService.isWithinWeightTolerance(300, 270));
    assertFalse(SubOrderService.isWithinWeightTolerance(300, 269));
    assertTrue(SubOrderService.isWithinWeightTolerance(300, 330));
    assertFalse(SubOrderService.isWithinWeightTolerance(300, 331));

    assertTrue(SubOrderService.isWithinWeightTolerance(505, 455));
    assertFalse(SubOrderService.isWithinWeightTolerance(505, 454));
    assertTrue(SubOrderService.isWithinWeightTolerance(505, 555));
    assertFalse(SubOrderService.isWithinWeightTolerance(505, 556));

    assertEquals(52500, Money.weightPrice(100000, 525, 1000));
    assertEquals(33300, Money.weightPrice(100000, 333, 1000));
  }

  @Test
  public void partC_shippingShopSelectionAndRatingsAndCommissionAndSeed1000() {
    // Shipping exact numbers
    assertEquals(15000, ShippingCalculator.feeAtDistance(20, 1, FeePolicy.DEFAULT));
    assertEquals(30000, ShippingCalculator.feeAtDistance(50, 2, FeePolicy.DEFAULT));
    assertEquals(33000, ShippingCalculator.feeAtDistance(50, 3, FeePolicy.DEFAULT));

    // Ratings exact numbers
    assertEquals(4.0, WalletComplaintService.calculateShopRating(0, 0), 0.0001);
    assertEquals(3.5, WalletComplaintService.calculateShopRating(1, 1), 0.0001);
    assertEquals(4.2857, WalletComplaintService.calculateShopRating(10, 2), 0.0001);

    // Complaint 2h and 2h + 1ms
    long t = 1_700_000_000_000L;
    assertTrue(WalletComplaintService.canSubmitComplaint(t, t + 7_200_000L));
    assertFalse(WalletComplaintService.canSubmitComplaint(t, t + 7_200_001L));

    // Commission half-up & non-negative payout
    assertEquals(501, Money.commission(10015, 5));
    assertEquals(9514, Money.netPayout(10015, 5));
    assertEquals(1001, Money.commission(10005, 10));
    assertEquals(9004, Money.netPayout(10005, 10));
    assertEquals(1000, Money.commission(10004, 10));
    assertEquals(9004, Money.netPayout(10004, 10));
    assertEquals(0, Money.netPayout(-1000, 10));
    assertEquals(0, SettlementService.calculateNetPayout(-1000, 5));

    // Seed #1000 hidden for new customer via customerHistory()
    DemoStore s = store();
    assertTrue(s.accounts().register("0988776655", "123456", DemoAccounts.Role.CUSTOMER, "Khách mới", ""));
    for (Order ord : s.orders().customerHistory()) {
      assertNotEquals("Seed #1000 must not be visible to new customer", 1000, ord.number());
    }

    // Single review per order
    s.orders().removeDemoSeed();
    assertTrue(s.accounts().login("0900000000", "123456"));
    Order oRev =
        new Order(
            5025,
            Collections.singletonList(
                new Line(unitProduct(925, "Rau", PRODUCE, "Sạp Rau Cô Lan", 20000), 0, 1, "", 20000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    oRev.customerPhone = "0900000000";
    oRev.walletCharged = true;
    oRev.dispatch();
    s.orders().add(oRev);
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(oRev, 0);
    s.orders().fillSampleMeasurements(oRev, 0);
    s.orders().attachPhotos(oRev, ImageCategory.SCALE, 0, Collections.singletonList("/s.jpg"), true);
    assertTrue(s.orders().prepareStop(oRev, 0));
    assertTrue(s.accounts().login("0900000007", "123456"));
    assertTrue(s.orders().claimTrip(oRev));
    s.orders().pickupStop(oRev, 0);
    oRev.photos.replaceHandoverPhotos(Collections.singletonList("/h.jpg"));
    s.orders().finishTrip(oRev);
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.orders().submitReview(oRev, new int[] {5, 5}, new String[] {"Tốt", "Nhanh"}));
    assertFalse("Second review on same order must be rejected", s.orders().submitReview(oRev, new int[] {1, 1}, new String[] {"Lại", "Lại"}));
  }

  // ==================== PART D: CANCEL AT ALL STAGES & WALLET RECONCILIATION ====================

  @Test
  public void partD_customerCancelAtPlacedDispatchingPreparingReadyWalletAudit() {
    DemoStore s = store();
    s.orders().removeDemoSeed();
    assertTrue(s.accounts().login("0900000000", "123456"));
    int initial = s.wallet().balance();
    assertEquals(500000, initial);

    // 1. PLACED -> cancelOrder succeeds & refunds 100% including ship
    Order oPlaced =
        new Order(
            5030,
            Collections.singletonList(
                new Line(unitProduct(930, "Món P", PRODUCE, "Sạp Rau Cô Lan", 50000), 0, 1, "", 50000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    oPlaced.customerPhone = "0900000000";
    oPlaced.walletCharged = true;
    s.orders().add(oPlaced);
    assertEquals(Stage.PLACED, oPlaced.stage());
    assertEquals(500000 - (57500 + 15000), s.wallet().balance());
    assertTrue(s.orders().cancelOrder(oPlaced));
    assertEquals(Stage.CANCELLED, oPlaced.stage());
    assertEquals(500000, s.wallet().balance());

    // 2. DISPATCHING -> cancelOrder rejected, wallet unchanged
    Order oFlow =
        new Order(
            5031,
            Collections.singletonList(
                new Line(unitProduct(931, "Món F", PRODUCE, "Sạp Rau Cô Lan", 50000), 0, 1, "", 50000)),
            new Address("Nhà", "18 Đường 12", 20, null),
            0,
            1,
            0,
            FeePolicy.DEFAULT);
    oFlow.customerPhone = "0900000000";
    oFlow.walletCharged = true;
    oFlow.dispatch();
    s.orders().add(oFlow);
    assertEquals(Stage.DISPATCHING, oFlow.stage());
    int afterPlace = s.wallet().balance();
    assertEquals(427500, afterPlace);
    assertFalse(s.orders().cancelOrder(oFlow));
    assertEquals(afterPlace, s.wallet().balance());

    // 3. PREPARING -> cancelOrder rejected, wallet unchanged
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(oFlow, 0);
    assertEquals(Stage.PREPARING, oFlow.stage());
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertFalse(s.orders().cancelOrder(oFlow));
    assertEquals(afterPlace, s.wallet().balance());

    // 4. READY -> cancelOrder rejected, wallet unchanged
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().fillSampleMeasurements(oFlow, 0);
    s.orders().attachPhotos(oFlow, ImageCategory.SCALE, 0, Collections.singletonList("/s.jpg"), true);
    assertTrue(s.orders().prepareStop(oFlow, 0));
    assertTrue(oFlow.allReady());
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertFalse(s.orders().cancelOrder(oFlow));
    assertEquals(afterPlace, s.wallet().balance());
  }

  @Test
  public void r4New03_apiBaseUrlUsesBuildConfigAndDebugDefaultsToLocalBackend() {
    assertTrue("Debug unit tests must run with BuildConfig.DEBUG=true", com.example.grocergo.BuildConfig.DEBUG);
    assertEquals("http://10.0.2.2:18088", com.example.grocergo.BuildConfig.API_BASE_URL);
    assertEquals(com.example.grocergo.BuildConfig.API_BASE_URL, RemoteActions.BASE);
    assertEquals(
        com.example.grocergo.BuildConfig.API_BASE_URL + "/v1/catalog/images/",
        ReferenceCatalog.IMAGE_BASE);
    assertFalse(
        "Debug build must not point at production URL",
        RemoteActions.BASE.contains("grocer.caohoangphuc.id.vn"));
  }
}
