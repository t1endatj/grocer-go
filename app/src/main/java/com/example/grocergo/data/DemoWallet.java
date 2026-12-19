package com.example.grocergo.data;

import com.example.grocergo.model.MarketData.Order;
import com.example.grocergo.model.MarketData.Stage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// tính số dư và lịch sử từ các lần nạp cùng vòng đời đơn hàng mẫu
public final class DemoWallet {
  private static final int OPENING_BALANCE = 500_000;
  private static final int MAX_TOP_UP_TOTAL = 10_000_000;
  private static final int[] AMOUNTS = {50_000, 100_000, 200_000, 500_000};

  public static final class Entry {
    public final String title, detail, id;
    public final int amount;
    public final long time;

    Entry(String title, String detail, int amount, long time) {
      this(
          title,
          detail,
          amount,
          time,
          "TX-"
              + java.util
                  .UUID
                  .nameUUIDFromBytes(
                      (title + "|" + detail + "|" + amount + "|" + time)
                          .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                  .toString());
    }

    Entry(String title, String detail, int amount, long time, String id) {
      this.title = title;
      this.detail = detail;
      this.amount = amount;
      this.time = time;
      this.id = id;
    }
  }

  private final Map<String, Integer> topUpTotals = new HashMap<>();
  private final Map<String, List<Entry>> topUps = new HashMap<>();
  private final DemoAccounts accounts;
  private final DemoOrders orders;
  private final Runnable persist;

  DemoWallet(DemoAccounts accounts, DemoOrders orders, Runnable persist) {
    this.accounts = accounts;
    this.orders = orders;
    this.persist = persist;
  }

  public static int[] amounts() {
    return AMOUNTS.clone();
  }

  public boolean topUp(int amount) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("topUp", amount);
      return true;
    }
    if (!accounts.isSignedIn()
        || accounts.role() != DemoAccounts.Role.CUSTOMER
        || !isPreset(amount)) return false;
    String customer = accounts.phone();
    int total = topUpTotals.getOrDefault(customer, 0);
    if (total > MAX_TOP_UP_TOTAL - amount) return false;
    topUpTotals.put(customer, total + amount);
    topUps
        .computeIfAbsent(customer, key -> new ArrayList<>())
        .add(topUpEntry(amount, System.currentTimeMillis()));
    persist.run();
    return true;
  }

  private static boolean isPreset(int amount) {
    for (int option : AMOUNTS) if (option == amount) return true;
    return false;
  }

  public int balance() {
    String customer = accounts.phone();
    long balance = OPENING_BALANCE + (long) topUpTotals.getOrDefault(customer, 0);
    for (Order order : orders.history()) {
      if (belongsTo(order, customer) && order.stage() != Stage.CANCELLED)
        balance -= order.isDelivered() ? order.total() - order.refundAmount() : order.activeHold();
      else if (isSampleRefund(order, customer)) balance += order.refundAmount();
    }
    return (int) Math.max(0, balance);
  }

  public int heldAmount() {
    int amount = 0;
    String customer = accounts.phone();
    for (Order order : orders.history()) {
      if (belongsTo(order, customer) && !order.isDelivered() && order.stage() != Stage.CANCELLED)
        amount += order.activeHold();
    }
    return amount;
  }

  public List<Entry> history() {
    String customer = accounts.phone();
    List<Entry> entries = new ArrayList<>();
    List<Entry> deposits = topUps.get(customer);
    int legacy = topUpTotals.getOrDefault(customer, 0);
    if (deposits != null) {
      entries.addAll(deposits);
      for (Entry entry : deposits) legacy -= entry.amount;
    }
    if (legacy > 0) entries.add(new Entry("Nạp tiền trước đây", "", legacy, 0));
    for (Order order : orders.history()) {
      if (belongsTo(order, customer)) addOrderEntries(entries, order);
      if ((belongsTo(order, customer) || isSampleRefund(order, customer))
          && order.refundAmount() > 0)
        entries.add(
            new Entry("Hoàn tiền khiếu nại", order.code(), order.refundAmount(), order.refundAt));
    }
    entries.sort(Comparator.comparingLong((Entry entry) -> entry.time).reversed());
    return entries;
  }

  private static boolean belongsTo(Order order, String customer) {
    return order.walletCharged && order.customerPhone.equals(customer);
  }

  private static boolean isSampleRefund(Order order, String customer) {
    return !order.walletCharged && !customer.isEmpty() && order.complainantPhone.equals(customer);
  }

  private static void addOrderEntries(List<Entry> entries, Order order) {
    entries.add(new Entry("Tạm giữ khi đặt đơn", order.code(), -order.hold(), order.placedAt));
    if (order.stage() == Stage.CANCELLED) {
      entries.add(
          new Entry(
              "Hoàn tạm giữ", order.code() + " · Đơn đã hủy", order.hold(), order.cancelledAt));
      return;
    }
    int remainingLineCap = order.cancelledLinesHold();
    for (int i = 0; i < order.lineCount() && remainingLineCap > 0; i++) {
      if (!order.isCancelledLine(i)) continue;
      int released = Math.min(remainingLineCap, order.lineHold(i));
      if (released <= 0) continue;
      remainingLineCap -= released;
      long time = order.lineCancelledAt[i] > 0 ? order.lineCancelledAt[i] : order.placedAt;
      entries.add(
          new Entry(
              "Hoàn tạm giữ món hủy",
              order.code() + " · " + order.line(i).product().name,
              released,
              time));
    }
    int deliveryRelease = order.cancelledDeliveryRelease();
    if (deliveryRelease > 0) {
      long time = order.latestLineCancelledAt();
      entries.add(
          new Entry(
              "Hoàn chênh lệch phí giao",
              order.code() + " · Giảm điểm lấy",
              deliveryRelease,
              time > 0 ? time : order.placedAt));
    }
    if (order.isDelivered()) {
      entries.add(
          new Entry(
              "Giải phóng khoản tạm giữ", order.code(), order.activeHold(), order.deliveredAt));
      entries.add(
          new Entry(
              "Thanh toán đơn",
              order.code() + " · Từ khoản tạm giữ",
              -order.total(),
              order.deliveredAt));
    }
  }

  private static Entry topUpEntry(int amount, long time) {
    return new Entry(
        "Nạp tiền thử nghiệm",
        "Không phải tiền thật",
        amount,
        time,
        "TOP-" + java.util.UUID.randomUUID());
  }

  void reset() {
    topUpTotals.clear();
    topUps.clear();
  }

  void writeState(JSONObject state) throws JSONException {
    state.put("walletTopUps", new JSONObject(topUpTotals));
    JSONObject ledger = new JSONObject();
    for (Map.Entry<String, List<Entry>> customer : topUps.entrySet()) {
      JSONArray deposits = new JSONArray();
      for (Entry deposit : customer.getValue())
        deposits.put(new JSONArray().put(deposit.amount).put(deposit.time).put(deposit.id));
      ledger.put(customer.getKey(), deposits);
    }
    state.put("walletDeposits", ledger);
  }

  void restoreState(JSONObject state) throws JSONException {
    JSONObject totals = state.optJSONObject("walletTopUps");
    if (totals != null) {
      Iterator<String> customers = totals.keys();
      while (customers.hasNext()) {
        String customer = customers.next();
        topUpTotals.put(customer, totals.optInt(customer));
      }
    }
    JSONObject ledger = state.optJSONObject("walletDeposits");
    if (ledger == null) return;
    Iterator<String> customers = ledger.keys();
    while (customers.hasNext()) {
      String customer = customers.next();
      JSONArray deposits = ledger.getJSONArray(customer);
      List<Entry> entries = new ArrayList<>();
      for (int i = 0; i < deposits.length(); i++) {
        JSONArray deposit = deposits.getJSONArray(i);
        entries.add(
            new Entry(
                "Nạp tiền thử nghiệm",
                "Không phải tiền thật",
                deposit.getInt(0),
                deposit.getLong(1),
                deposit.optString(2, "TOP-" + customer + "-" + i + "-" + deposit.getLong(1))));
      }
      topUps.put(customer, entries);
    }
  }
}
