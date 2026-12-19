package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.model.MarketData.*;
import com.example.grocergo.service.SettlementService;
import com.example.grocergo.service.SubOrderService;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;

/** Regression tests covering QA fixes BUG-01 through BUG-08. */
public class BusinessLogicQaRegressionTest {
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

  private Product dryProduct(int id, String name, String shop, int price) {
    return new Product(
        id,
        name,
        3,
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

  private long timeOf(long dayMillis, int hour, int minute) {
    Calendar cal = Calendar.getInstance();
    cal.setTimeInMillis(dayMillis);
    cal.set(Calendar.HOUR_OF_DAY, hour);
    cal.set(Calendar.MINUTE, minute);
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  // BUG-01: 6 khung đồ khô cố định và ranh giới >= 60 phút
  @Test
  public void dryCartGetsSixFixedSlotsWithSixtyMinuteBoundary() {
    DemoStore s = store();
    long today = DeliveryWindows.day(System.currentTimeMillis(), 0);
    List<DeliveryWindows.Slot> drySlots = DeliveryWindows.slots(false, s.admin().areas);
    assertEquals(6, drySlots.size());
    assertEquals("09:00 – 11:00", drySlots.get(0).label);
    assertEquals("15:00 – 17:00", drySlots.get(3).label);
    assertEquals("19:00 – 21:00", drySlots.get(5).label);

    DeliveryWindows.Slot slot1517 = drySlots.get(3);
    assertTrue(slot1517.available(today, timeOf(today, 14, 0)));
    assertFalse(slot1517.available(today, timeOf(today, 14, 1)));

    List<DeliveryWindows.Slot> freshSlots = DeliveryWindows.slots(true, s.admin().areas);
    assertFalse(freshSlots.isEmpty());
    assertTrue(freshSlots.stream().noneMatch(x -> x.label.equals("15:00 – 17:00")));

    // Ngoài vùng phục vụ (không có khu vực đang mở) -> trả rỗng
    List<AdminStore.Area> closedOnly =
        Collections.singletonList(
            new AdminStore.Area("Closed", 4, 8, "07:30", "08:30", "09:30", false, THAO_DIEN));
    assertTrue(DeliveryWindows.slots(false, closedOnly).isEmpty());
  }

  // BUG-02: chuyển sạp thay thế phải lấy todayPrice() thay vì giá gốc
  @Test
  public void reportOutOfStockUsesReplacementTodayPrice() {
    DemoStore s = store();
    // S07 (0900000011) bán Cá chẽm tươi (productId = 4), giá gốc 142.000đ/kg
    assertTrue(s.accounts().login("0900000011", "123456"));
    Listing s07Fish = null;
    for (Listing l : s.sellerListings()) if (l.productId == 4) s07Fish = l;
    assertNotNull(s07Fish);
    assertTrue(s.saveDailyListing(s07Fish, SaleDay.date(0), 128000, true, 10, 2));

    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.add(4, 500, ""));
    Order order = s.checkoutPreview();
    order.dispatch();
    int fishStop = -1;
    for (int i = 0; i < order.stops().size(); i++) {
      if (order.stops().get(i).shop.equals("Sạp Cá Anh Tư")) fishStop = i;
    }
    assertTrue(fishStop >= 0);
    // Đăng nhập đúng chủ sạp S02 (Sạp Cá Anh Tư) trước khi báo hết hàng (NEW-04)
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(order, fishStop, 0);
    assertEquals("Sạp Cá Chú Sáu", order.assignedShop(0));
    assertEquals(128000, order.replacementPrices[0]);
  }

  // BUG-03: hủy dòng cuối của sạp còn lại khi sạp kia đã READY phải ghi readyAt
  @Test
  public void cancellingLastItemOfRemainingStopSetsReadyAt() {
    DemoStore s = store();
    Order order =
        new Order(
            2100,
            Arrays.asList(
                new Line(dryProduct(901, "Gạo A", "Sạp Rau Cô Lan", 30000), 0, 1, "", 30000),
                new Line(dryProduct(902, "Gạo B", "Sạp Cá Anh Tư", 40000), 0, 1, "", 40000)),
            s.address(),
            0,
            1, // hủy ngay khi hết hàng
            0,
            FeePolicy.DEFAULT);
    order.dispatch();
    s.orders().add(order);

    int stopA = order.stops().get(0).shop.equals("Sạp Rau Cô Lan") ? 0 : 1;
    int stopB = 1 - stopA;
    int lineB = order.stops().get(stopB).lineIndexes().get(0);

    // Sạp A chốt READY
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(order, stopA);
    order.setActualPrice(stopA, order.stops().get(stopA).lineIndexes().get(0), 30000);
    assertTrue(s.orders().prepareStop(order, stopA));
    assertFalse(order.allReady());
    assertEquals(0L, order.readyAt);

    // Sạp B (S02 - Sạp Cá Anh Tư) báo hết hàng dòng cuối -> hủy dòng, sạp A đã READY nên order.readyAt phải > 0
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.reportOutOfStock(order, stopB, lineB);
    assertTrue(order.allReady());
    assertTrue(order.readyAt > 0L);
  }

  // BUG-04: acceptStop / prepareStop phải chặn sạp khác
  @Test
  public void sellerCannotAcceptOrPrepareAnotherShopsStop() {
    DemoStore s = store();
    Order order =
        new Order(
            2200,
            Collections.singletonList(
                new Line(dryProduct(903, "Đồ khô", "Sạp Cá Anh Tư", 30000), 0, 1, "", 30000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order.dispatch();
    s.orders().add(order);

    // S01 (Sạp Rau Cô Lan) không được phép thao tác đơn của S02 (Sạp Cá Anh Tư)
    assertTrue(s.accounts().login("0900000002", "123456"));
    s.orders().acceptStop(order, 0);
    assertEquals(StopState.PENDING, order.stops().get(0).state());
    assertFalse(s.orders().prepareStop(order, 0));

    // S02 (đúng chủ sạp) thao tác được
    assertTrue(s.accounts().login("0900000003", "123456"));
    s.orders().acceptStop(order, 0);
    assertEquals(StopState.ACCEPTED, order.stops().get(0).state());
    order.setActualPrice(0, 0, 30000);
    assertTrue(s.orders().prepareStop(order, 0));
    assertEquals(StopState.READY, order.stops().get(0).state());
  }

  // BUG-05: dung sai cân ±10% dùng số nguyên nhất quán giữa Line và SubOrderService
  @Test
  public void weightToleranceUsesConsistentIntegerMath() {
    assertTrue(SubOrderService.isWithinWeightTolerance(500, 450));
    assertFalse(SubOrderService.isWithinWeightTolerance(500, 449));
    assertTrue(SubOrderService.isWithinWeightTolerance(500, 550));
    assertFalse(SubOrderService.isWithinWeightTolerance(500, 551));

    // Số lẻ 505g: 505 * 1.1 = 555.5 -> max = 555g (cả Line và SubOrderService phải khớp)
    Product cucumber = product(1);
    Line line505 = new Line(cucumber, 0, 505, "", cucumber.price);
    assertEquals(455, line505.minWeight());
    assertEquals(555, line505.maxWeight());
    assertTrue(line505.validWeight(555));
    assertTrue(SubOrderService.isWithinWeightTolerance(505, 555));
    assertFalse(line505.validWeight(556));
    assertFalse(SubOrderService.isWithinWeightTolerance(505, 556));
  }

  // BUG-06: món chưa ghép được sạp (isAwaitingShop) không bị tính vào tổng/tạm giữ
  @Test
  public void awaitingShopLineIsExcludedFromQuoteAndHold() {
    Product assigned = dryProduct(904, "Món có sạp", "Sạp Rau Cô Lan", 100000);
    Product unassigned = assigned.atShop("", 50000);
    assertTrue(unassigned.isAwaitingShop());

    Order order =
        new Order(
            2300,
            Arrays.asList(
                new Line(assigned, 0, 1, "", 100000), new Line(unassigned, 0, 1, "", 50000)),
            new Address("Nhà", "18 Đường số 12", 24, THAO_DIEN),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    Quote q = order.currentQuote();
    assertEquals(100000, q.goods);
    assertEquals(SettlementService.calculateHoldAmount(q.goods, q.delivery), q.hold());
  }

  // BUG-08: hoa hồng làm tròn nửa lên và không lộ đơn mẫu #1000 cho khách mới
  @Test
  public void commissionRoundsHalfUpAndSampleOrderIsDemoOnly() {
    Order order =
        new Order(
            2400,
            Collections.singletonList(
                new Line(dryProduct(905, "Hàng lẻ", "Sạp Test", 10015), 0, 1, "", 10015)),
            new Address("Nhà", "18 Đường số 12", 24, THAO_DIEN),
            0,
            0,
            0,
            new FeePolicy(15000, 20, 4000, 3000, 5));
    // 10.015 * 5% = 500,75 -> làm tròn 501đ; net payout = 10.015 - 501 = 9.514đ
    assertEquals(501, order.commission(10015));
    assertEquals(9514, SettlementService.calculateNetPayout(10015, 5));

    DemoStore s = store();
    assertTrue(
        s.accounts()
            .register("0911111111", "123456", DemoAccounts.Role.CUSTOMER, "Khách mới", ""));
    assertTrue(s.orders().customerHistory().isEmpty());

    assertTrue(s.accounts().login("0900000000", "123456"));
    assertFalse(s.orders().customerHistory().isEmpty());
  }
}
