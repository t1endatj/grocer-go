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
    s.admin().areas.add(area("Far away", true, 1, 2, new GeoPoint(20, 105), "08:00", "09:00"));
    assertFalse(s.hasDeliveryCoverage());
    assertTrue(s.marketCatalog().isEmpty());
    assertTrue(s.deliverySlots().isEmpty());
  }
}
