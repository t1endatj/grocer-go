package com.example.grocergo.data;

import static org.junit.Assert.*;

import android.content.SharedPreferences;
import com.example.grocergo.model.MarketData.*;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;

public class SettlementLedgerTest {
  private DemoStore store() {
    Map<String, String> values = new HashMap<>();
    Object editor =
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class[] {SharedPreferences.Editor.class},
            (p, m, a) -> {
              if (m.getName().equals("putString")) values.put((String) a[0], (String) a[1]);
              return m.getReturnType() == SharedPreferences.Editor.class ? p : null;
            });
    SharedPreferences prefs =
        (SharedPreferences)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[] {SharedPreferences.class},
                (p, m, a) ->
                    m.getName().equals("getString")
                        ? values.getOrDefault(a[0], (String) a[1])
                        : m.getName().equals("edit") ? editor : null);
    return new DemoStore(prefs);
  }

  private Order delivered(DemoStore s) {
    Product product =
        new Product(
            500,
            "Hàng thử",
            3,
            0,
            100000,
            1,
            "gói",
            "Sạp Test",
            "VN",
            "Khô",
            "",
            new String[] {"Để nguyên"},
            new int[] {0});
    Order order =
        new Order(
            2000,
            Arrays.asList(new Line(product, 0, 1, "", 100000)),
            s.address(),
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order.customerPhone = "0900000000";
    order.walletCharged = true;
    order.delivered = true;
    order.deliveredAt = System.currentTimeMillis();
    order.actualPrices[0] = 100000;
    s.orders().add(order);
    return order;
  }

  @Test
  public void ledgerMovementsMatchBalanceAfterSettlement() {
    DemoStore s = store();
    assertTrue(s.accounts().login("0900000000", "123456"));
    Order order = delivered(s);
    int movement = s.wallet().history().stream().mapToInt(e -> e.amount).sum();
    assertEquals(-order.total(), movement);
    assertEquals(500000 + movement, s.wallet().balance());
  }

  @Test
  public void payoutCannotBeRecordedTwice() {
    DemoStore s = store();
    assertTrue(s.accounts().login("0900000001", "123456"));
    delivered(s);
    assertTrue(s.orders().recordPayout("Sạp Test"));
    assertFalse(s.orders().recordPayout("Sạp Test"));
    assertEquals(1, s.orders().payoutHistory().size());
    assertEquals(0, s.orders().payouts().get("Sạp Test").balance());
  }
}
