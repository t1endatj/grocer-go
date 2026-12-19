package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.service.Money;
import com.example.grocergo.service.SettlementService;
import com.example.grocergo.service.ShippingCalculator;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;

/** Unit tests cho Nhóm 1 (Tiền): NEW-01, NEW-02, NEW-06, NEW-08, NEW-09. */
public class Group1MoneyFixesTest {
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

  private Product weightProduct(int id, String name, int department, String shop, int pricePerKg) {
    return new Product(
        id,
        name,
        department,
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

  private Product unitProduct(int id, String name, int department, String shop, int price) {
    return new Product(
        id,
        name,
        department,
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

  // NEW-01 / TC-24, 25, 27, 35: ship không nhân 115%, đối chiếu ví 600k -> 470k -> 480k / 600k
  @Test
  public void new01_holdExcludesShippingAndMatchesWalletLifecycle() {
    assertEquals(130000, SettlementService.calculateHoldAmount(100000, 15000));
    assertEquals(156000, SettlementService.calculateHoldAmount(120000, 18000));

    DemoStore s = store();
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.wallet().topUp(100000));
    assertEquals(600000, s.wallet().balance());

    Address near2km = new Address("Nhà 2km", "Đường 12", 20, null);
    Order order =
        new Order(
            3001,
            Collections.singletonList(
                new Line(weightProduct(950, "Thịt bò", MEAT, "Sạp A", 100000), 0, 1000, "", 100000)),
            near2km,
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order.customerPhone = "0900000000";
    order.walletCharged = true;
    order.placedAt = 1_000L;
    assertEquals(15000, order.currentQuote().delivery);
    assertEquals(130000, order.hold());

    s.orders().add(order);
    assertEquals(470000, s.wallet().balance());
    assertEquals(130000, s.wallet().heldAmount());

    // Hoàn tất: thực tế 105.000 hàng + 15.000 ship = 120.000 -> ví 480.000, thừa 10.000
    order.weights[0] = 1050;
    order.actualPrices[0] = 105000;
    order.stops.get(0).state = StopState.PICKED;
    order.claimed = true;
    order.delivered = true;
    order.deliveredAt = 2_000L;

    assertEquals(120000, order.total());
    assertEquals(10000, order.hold() - order.total());
    assertEquals(480000, s.wallet().balance());
    assertEquals(0, s.wallet().heldAmount());
    int ledgerDelta =
        s.wallet().history().stream()
            .filter(e -> !e.title.contains("Nạp tiền"))
            .mapToInt(e -> e.amount)
            .sum();
    assertEquals(-120000, ledgerDelta);

    // Hủy toàn đơn -> ví về đúng 600.000
    Order cancelled =
        new Order(
            3002,
            Collections.singletonList(
                new Line(weightProduct(951, "Thịt gà", MEAT, "Sạp A", 100000), 0, 1000, "", 100000)),
            near2km,
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    cancelled.customerPhone = "0900000000";
    cancelled.walletCharged = true;
    cancelled.placedAt = 3_000L;
    s.orders().add(cancelled);
    assertEquals(480000 - 130000, s.wallet().balance());
    assertTrue(s.orders().cancelOrder(cancelled));
    assertEquals(480000, s.wallet().balance());
    assertEquals(0, s.wallet().heldAmount());
  }

  // NEW-08 / TC-10, 26: hủy món sau khi đặt giải phóng ngay ceil(115%) + chênh lệch ship & ghi sổ ví
  @Test
  public void new08_cancellingLineAfterPlacementReleasesHoldImmediatelyAndRecordsLedger() {
    DemoStore s = store();
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.wallet().topUp(100000)); // 600.000đ

    Address near2km = new Address("Nhà", "Đường 12", 20, null);
    Order order =
        new Order(
            3003,
            Arrays.asList(
                new Line(unitProduct(952, "Gạo A", DRY_GOODS, "Sạp Rau Cô Lan", 100000), 0, 1, "", 100000),
                new Line(unitProduct(953, "Mì B", DRY_GOODS, "Sạp Cá Anh Tư", 80000), 0, 1, "", 80000)),
            near2km,
            0,
            1, // hủy món nếu hết hàng
            0,
            FeePolicy.DEFAULT);
    order.customerPhone = "0900000000";
    order.walletCharged = true;
    order.lockedPrices = true;
    order.placedAt = 1_000L;
    order.dispatch();
    s.orders().add(order);

    // 2 stops: distance = 20 + 5 = 25 (2.5km) -> ship = 15000 + 2000 + 3000 = 20000
    // Goods = 180000 -> holdGoods = 207000 -> total hold = 227000
    assertEquals(20000, order.currentQuote().delivery);
    assertEquals(227000, order.hold());
    assertEquals(600000 - 227000, s.wallet().balance());

    // Hủy dòng 1 (80.000đ -> lineHold = 92.000đ); stop giảm từ 2 -> 1 (ship giảm 20.000 -> 15.000, chênh 5.000đ)
    int stopB = order.stops().get(0).shop.equals("Sạp Cá Anh Tư") ? 0 : 1;
    order.reportStock(stopB, 1, "", 0, null);

    assertTrue(order.isCancelledLine(1));
    assertEquals(92000, order.cancelledLinesHold());
    assertEquals(5000, order.cancelledDeliveryRelease());
    assertEquals(130000, order.activeHold()); // đúng bằng 115%*100k + 15k ship
    assertEquals(600000 - 130000, s.wallet().balance());
    assertEquals(130000, s.wallet().heldAmount());
    assertTrue(
        s.wallet().history().stream()
            .anyMatch(e -> e.title.equals("Hoàn tạm giữ món hủy") && e.amount == 92000));

    // Khi đơn hoàn tất (100k hàng + 15k ship = 115k), tổng sổ ví vẫn khớp chính xác số dư
    order.actualPrices[0] = 100000;
    order.stops.get(0).state = StopState.PICKED;
    order.claimed = true;
    order.delivered = true;
    order.deliveredAt = 5_000L;
    assertEquals(115000, order.total());
    assertEquals(600000 - 115000, s.wallet().balance());
    int allMovements = s.wallet().history().stream().mapToInt(e -> e.amount).sum();
    assertEquals(500000 + allMovements, s.wallet().balance());
  }

  // NEW-08 / TC-10: chuyển sạp lần 2 bị chặn, hủy món và giải phóng ngay 115% tạm giữ của món đó
  @Test
  public void new08_secondOutOfStockCancelsLineAndReleasesHoldImmediately() {
    DemoStore s = store();
    assertTrue(s.accounts().login("0900000000", "123456"));
    assertTrue(s.wallet().topUp(100000)); // 600.000đ

    Address near2km = new Address("Nhà", "Đường 12", 20, null);
    Order order =
        new Order(
            3007,
            Arrays.asList(
                new Line(unitProduct(960, "Gạo A", DRY_GOODS, "Sạp A", 100000), 0, 1, "", 100000),
                new Line(unitProduct(961, "Cá B", MEAT, "Sạp B", 80000), 0, 1, "", 80000)),
            near2km,
            0,
            0, // cho phép tìm sạp khác
            0,
            FeePolicy.DEFAULT);
    order.customerPhone = "0900000000";
    order.walletCharged = true;
    order.lockedPrices = true;
    order.placedAt = 1_000L;
    order.dispatch();
    s.orders().add(order);
    int balanceAfterPlace = s.wallet().balance();

    // Lần 1: chuyển dòng 1 từ Sạp B -> Sạp C (giá 80.000đ)
    int stopB = order.stops().get(0).shop.equals("Sạp B") ? 0 : 1;
    order.reportStock(stopB, 1, "Sạp C", 80000, null);
    assertFalse(order.isCancelledLine(1));
    assertEquals("Sạp C", order.assignedShop(1));
    assertEquals(balanceAfterPlace, s.wallet().balance());

    // Lần 2: Sạp C tiếp tục báo hết hàng -> chặn chuyển tiếp, hủy món và giải phóng 92.000đ + 5.000đ chênh ship ngay
    int stopC = order.stops().get(0).shop.equals("Sạp C") ? 0 : 1;
    order.reportStock(stopC, 1, "Sạp D", 80000, null);
    assertTrue(order.isCancelledLine(1));
    assertEquals(92000, order.cancelledLinesHold());
    assertEquals(balanceAfterPlace + 92000 + 5000, s.wallet().balance());
  }

  // NEW-02 / TC-09: chuyển sạp vượt phần tạm giữ (100k giữ 115k, sạp mới 120k) phải bị loại, không treo canReady()
  @Test
  public void new02_reassignmentRejectsReplacementExceedingLineHold() {
    DemoStore s = store();
    // Dùng Cá chẽm tươi (productId=4): S02 (Sạp Cá Anh Tư) đặt 100.000đ/kg; S07 (Sạp Cá Chú Sáu) đặt 120.000đ/kg (120% > 115% hold!)
    assertTrue(s.accounts().login("0900000003", "123456")); // S02
    Listing s02Fish = null;
    for (Listing l : s.sellerListings()) if (l.productId == 4) s02Fish = l;
    assertNotNull(s02Fish);
    assertTrue(s.saveDailyListing(s02Fish, SaleDay.date(0), 100000, true, 10, 2));

    assertTrue(s.accounts().login("0900000011", "123456")); // S07
    Listing s07Fish = null;
    for (Listing l : s.sellerListings()) if (l.productId == 4) s07Fish = l;
    assertNotNull(s07Fish);
    assertTrue(s.saveDailyListing(s07Fish, SaleDay.date(0), 120000, true, 10, 2));

    // Khách đặt 1 kg = 100.000đ (giữ 115.000đ) + 1 món phụ để đơn không bị hủy toàn bộ
    assertTrue(s.accounts().login("0900000000", "123456"));
    Product fish = weightProduct(4, "Cá chẽm tươi", MEAT, "Sạp Cá Anh Tư", 100000);
    Product side = unitProduct(955, "Rau ăn kèm", PRODUCE, "Sạp Rau Cô Lan", 20000);
    Order order =
        new Order(
            3004,
            Arrays.asList(
                new Line(fish, 0, 1000, "", 100000), new Line(side, 0, 1, "", 20000)),
            s.address(),
            0,
            0, // chọn tìm sạp khác
            0,
            FeePolicy.DEFAULT);
    order.lockedPrices = true;
    order.dispatch();
    assertEquals(115000, order.lineHold(0));

    int fishStop = order.stops().get(0).shop.equals("Sạp Cá Anh Tư") ? 0 : 1;
    assertTrue(s.accounts().login("0900000003", "123456")); // S02 báo hết hàng
    s.reportOutOfStock(order, fishStop, 0);

    // S07 giá 120.000 > 115.000 bị loại -> món 0 bị hủy (không gán S07 để gây treo canReady)
    assertTrue(order.isCancelledLine(0));
    assertFalse(order.exceedsHold());
  }

  // NEW-06: đồ khô khi chuyển sạp cũng phải tuân thủ trần giá 120%
  @Test
  public void new06_dryGoodsReassignmentEnforces120PercentCap() {
    DemoStore s = store();
    // productId = 6 (Gạo thơm): S04 (0900000005 - Tiệm Gạo Hương Đồng) và S08 (0900000012 - Tiệm Gạo Chợ Mới)
    assertTrue(s.accounts().login("0900000005", "123456"));
    Listing s04Rice = null;
    for (Listing l : s.sellerListings()) if (l.productId == 6) s04Rice = l;
    assertNotNull(s04Rice);
    assertTrue(s.saveDailyListing(s04Rice, SaleDay.date(0), 100000, true, 10, 2));

    // Đặt sạp thay thế S08 = 121.000đ (121% > 120%) -> phải bị loại dù là đồ khô
    assertTrue(s.accounts().login("0900000012", "123456"));
    Listing s08Rice = null;
    for (Listing l : s.sellerListings()) if (l.productId == 6) s08Rice = l;
    assertNotNull(s08Rice);
    assertTrue(s.saveDailyListing(s08Rice, SaleDay.date(0), 121000, true, 10, 2));

    Product rice = unitProduct(6, "Gạo thơm", DRY_GOODS, "Tiệm Gạo Hương Đồng", 100000);
    Order order =
        new Order(
            3005,
            Collections.singletonList(new Line(rice, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order.dispatch();
    assertTrue(s.accounts().login("0900000005", "123456")); // S04 báo hết hàng
    s.reportOutOfStock(order, 0, 0);
    assertTrue(order.isCancelledLine(0));

    // Hạ giá S08 xuống 115.000đ (<= 120% và <= 115% hold) -> được chuyển sang S08
    assertTrue(s.accounts().login("0900000012", "123456"));
    assertTrue(s.saveDailyListing(s08Rice, SaleDay.date(0), 115000, true, 10, 2));
    Order order2 =
        new Order(
            3006,
            Collections.singletonList(new Line(rice, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order2.dispatch();
    assertTrue(s.accounts().login("0900000005", "123456")); // S04 báo hết hàng
    s.reportOutOfStock(order2, 0, 0);
    assertFalse(order2.isCancelledLine(0));
    assertEquals("Tiệm Gạo Chợ Mới", order2.assignedShop(0));
    assertEquals(115000, order2.replacementPrices[0]);
  }

  // NEW-09 / TC-23: tập trung làm tròn tiền trong Money, bảo toàn test hoa hồng & phí ship
  @Test
  public void new09_moneyCentralizesAllRoundingRules() {
    // Hoa hồng half-up: 501 / 1.001 / 1.000; thực nhận 9.514 / 9.004 / 9.004
    assertEquals(501, Money.commission(10015, 5));
    assertEquals(9514, Money.netPayout(10015, 5));
    assertEquals(9514, SettlementService.calculateNetPayout(10015, 5));

    assertEquals(1001, Money.commission(10005, 10));
    assertEquals(9004, Money.netPayout(10005, 10));
    assertEquals(1000, Money.commission(10004, 10));
    assertEquals(9004, Money.netPayout(10004, 10));

    // Phí ship tập trung
    assertEquals(15000, ShippingCalculator.feeAtDistance(20, 1, FeePolicy.DEFAULT));
    assertEquals(30000, ShippingCalculator.feeAtDistance(50, 2, FeePolicy.DEFAULT));
    assertEquals(33000, ShippingCalculator.feeAtDistance(50, 3, FeePolicy.DEFAULT));

    // Thành tiền theo cân
    assertEquals(52500, Money.weightPrice(100000, 525, 1000));
    assertEquals(33300, Money.weightPrice(100000, 333, 1000));
  }
}
