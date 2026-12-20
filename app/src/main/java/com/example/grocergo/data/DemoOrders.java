package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;

import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.service.WalletComplaintService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// xử lý vòng đời đơn mẫu và lưu các thay đổi của đơn
public final class DemoOrders {
  /**
   * Listener phục vụ đồng bộ trạng thái đơn theo thời gian thực (UC05 / Firestore
   * SnapshotListener).
   */
  public interface OrderListener {
    void onOrdersChanged();
  }

  private final List<Order> orders = new ArrayList<>();
  private final List<Order> history = Collections.unmodifiableList(orders);
  private final List<OrderListener> listeners = new CopyOnWriteArrayList<>();
  private final DemoAccounts accounts;
  private final Runnable persist;

  DemoOrders(DemoAccounts accounts, Runnable persist) {
    this.accounts = accounts;
    this.persist = persist;
  }

  public void addListener(OrderListener listener) {
    if (listener != null && !listeners.contains(listener)) listeners.add(listener);
  }

  public void removeListener(OrderListener listener) {
    listeners.remove(listener);
  }

  private void commitChange() {
    persist.run();
    for (OrderListener listener : listeners) listener.onOrdersChanged();
  }

  public List<Order> history() {
    return history;
  }

  // lọc đơn theo tài khoản khách hiện tại; chỉ hiện đơn mẫu chưa tính ví cho tài khoản khách mẫu
  public List<Order> customerHistory() {
    String phone = accounts.phone();
    boolean demoCustomer = phone.isEmpty() || "0900000000".equals(phone);
    List<Order> result = new ArrayList<>();
    for (Order order : orders) {
      if ((demoCustomer && !order.walletCharged)
          || (order.walletCharged && order.customerPhone.equals(phone))) result.add(order);
    }
    return result;
  }

  public int latestNumber() {
    return orders.isEmpty() ? 1000 : orders.get(0).number;
  }

  /** Only the old built-in order #1000 is a fixture, never a customer transaction. */
  public void removeDemoSeed() {
    orders.removeIf(order -> order.number == 1000 && !order.walletCharged);
  }

  public Order find(int number) {
    Order exact = findExact(number);
    return exact != null ? exact : orders.isEmpty() ? null : orders.get(0);
  }

  public Order findExact(int number) {
    for (Order order : orders) if (order.number == number) return order;
    return null;
  }

  public Set<String> referencedPhotoPaths() {
    Set<String> refs = new LinkedHashSet<>();
    for (Order order : orders) refs.addAll(order.photos.allPhotoPaths());
    return refs;
  }

  void reset(Address address) {
    orders.clear();
    orders.add(seedOrder(address));
  }

  void add(Order order) {
    orders.add(0, order);
    for (OrderListener listener : listeners) listener.onOrdersChanged();
  }

  boolean canActForShop(String shop) {
    if (accounts.isAdmin()) return true;
    AdminStore.Partner partner = accounts.partner();
    return partner != null
        && !partner.driver
        && partner.status == AdminStore.PartnerStatus.APPROVED
        && partner.name.equals(shop);
  }

  private boolean canActForStop(Order order, int stop) {
    return order != null
        && stop >= 0
        && stop < order.stops().size()
        && canActForShop(order.stops().get(stop).shop);
  }

  public void acceptStop(Order order, int stop) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("acceptStop", order.number(), stop);
      return;
    }
    if (stop < 0 || stop >= order.stops().size() || !canActForShop(order.stops().get(stop).shop))
      return;
    order.accept(stop);
    if (order.preparingAt == 0) order.preparingAt = System.currentTimeMillis();
    commitChange();
  }

  public boolean dispatchDue(long now) {
    if (RemoteActions.enabled()) return false;
    boolean changed = false;
    for (Order order : orders) {
      if (order.stage() != Stage.PLACED || now < order.dispatchAt || order.isOverdue(now)) continue;
      order.dispatch();
      order.dispatchedAt = now;
      if (order.stage() == Stage.CANCELLED) order.cancelledAt = now;
      changed = true;
    }
    if (changed) commitChange();
    return changed;
  }

  public long nextDispatchAt() {
    if (RemoteActions.enabled()) return Long.MAX_VALUE;
    long next = Long.MAX_VALUE;
    long now = System.currentTimeMillis();
    for (Order order : orders) {
      if (order.stage() == Stage.PLACED && !order.isOverdue(now))
        next = Math.min(next, order.dispatchAt);
    }
    return next;
  }

  // chỉ cho chủ đơn hủy khi đơn chưa bắt đầu phân sạp
  public boolean cancelOrder(Order order) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("cancelOrder", order.number());
      return true;
    }
    if (!canCancelOrder(order) || !order.cancel()) return false;
    order.cancelledAt = System.currentTimeMillis();
    commitChange();
    return true;
  }

  public boolean canCancelOrder(Order order) {
    return order.stage() == Stage.PLACED && order.customerPhone.equals(accounts.phone());
  }

  public boolean cancelOverdue(Order order, long now) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("cancelOverdue", order.number());
      return true;
    }
    if (!accounts.isAdmin() || !orders.contains(order) || !order.cancelOverdue(now)) return false;
    order.cancelledAt = now;
    commitChange();
    return true;
  }

  public void fillSampleMeasurements(Order order, int stop) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("fillSampleMeasurements", order.number(), stop);
      return;
    }
    if (!canActForStop(order, stop)) return;
    order.fillSampleMeasurements(stop);
    commitChange();
  }

  public void updateWeight(Order order, int stop, int line, int grams) {
    if (RemoteActions.enabled())
      RemoteActions.draft("updateWeight", order.number(), stop, line, grams);
    if (!canActForStop(order, stop)) return;
    order.weigh(stop, line, grams);
    commitChange();
  }

  public void updateActualPrice(Order order, int stop, int line, int amount) {
    if (RemoteActions.enabled())
      RemoteActions.draft("updateActualPrice", order.number(), stop, line, amount);
    if (!canActForStop(order, stop)) return;
    order.setActualPrice(stop, line, amount);
    commitChange();
  }

  /**
   * Gắn danh sách đường dẫn ảnh đã lưu vào đúng nhóm ảnh của đơn và trả về các đường dẫn cũ bị thay
   * thế.
   */
  public List<String> attachPhotos(
      Order order,
      ImageCategory category,
      int lineIndex,
      List<String> paths,
      boolean replaceExisting) {
    if (RemoteActions.enabled()) {
      RemoteActions.send(
          "attachPhotos",
          order.number(),
          category.name(),
          lineIndex,
          new JSONArray(paths),
          replaceExisting);
      return Collections.emptyList();
    }
    if (order == null || category == null || paths == null) return Collections.emptyList();
    if (paths.isEmpty() && !(category == ImageCategory.REVIEW && replaceExisting))
      return Collections.emptyList();
    List<String> replaced;
    switch (category) {
      case SCALE:
        {
          if (lineIndex < 0 || lineIndex >= order.lineCount() || order.isCancelledLine(lineIndex))
            return Collections.emptyList();
          Stop targetStop = null;
          for (Stop stop : order.stops()) {
            if (stop.lineIndexes().contains(lineIndex)) {
              targetStop = stop;
              break;
            }
          }
          if (targetStop == null
              || !canActForShop(targetStop.shop)
              || targetStop.state != StopState.ACCEPTED) return Collections.emptyList();
          replaced =
              replaceExisting
                  ? order.photos.replaceScalePhotos(lineIndex, paths)
                  : addAndReturnEmpty(order.photos.addScalePhotos(lineIndex, paths));
          break;
        }
      case HANDOVER:
        replaced =
            replaceExisting
                ? order.photos.replaceHandoverPhotos(paths)
                : addAndReturnEmpty(order.photos.addHandoverPhotos(paths));
        break;
      case COMPLAINT:
        replaced =
            replaceExisting
                ? order.photos.replaceComplaintPhotos(paths)
                : addAndReturnEmpty(order.photos.addComplaintPhotos(paths));
        break;
      case REVIEW:
        if (!order.isDelivered() || order.isReviewed()) return Collections.emptyList();
        replaced =
            replaceExisting
                ? order.photos.replaceReviewPhotos(lineIndex, paths)
                : addAndReturnEmpty(order.photos.addReviewPhotos(lineIndex, paths));
        break;
      default:
        return Collections.emptyList();
    }
    commitChange();
    return replaced;
  }

  private static List<String> addAndReturnEmpty(List<String> ignoredAdded) {
    return Collections.emptyList();
  }

  public void attachOrderPhoto(Order order, int line, String photo) {
    if (photo == null || photo.isEmpty()) return;
    if (line < 0)
      attachPhotos(order, ImageCategory.HANDOVER, -1, Collections.singletonList(photo), true);
    else attachPhotos(order, ImageCategory.SCALE, line, Collections.singletonList(photo), true);
  }

  public boolean prepareStop(Order order, int stop) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("prepareStop", order.number(), stop);
      return true;
    }
    if (stop < 0 || stop >= order.stops().size() || !canActForShop(order.stops().get(stop).shop))
      return false;
    if (!order.markReady(stop)) return false;
    if (order.allReady() && order.readyAt == 0) order.readyAt = System.currentTimeMillis();
    commitChange();
    return true;
  }

  // chặn nhận trùng chuyến và chặn tài xế đang có chuyến chưa hoàn tất
  public synchronized boolean claimTrip(Order order) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("claimTrip", order.number());
      return true;
    }
    AdminStore.Partner driver = accounts.partner();
    if (driver == null
        || !driver.driver
        || driver.status != AdminStore.PartnerStatus.APPROVED
        || !orders.contains(order)
        || order.isClaimed()
        || !order.allReady()
        || order.isDelivered()
        || hasActiveTrip()
        || !isAvailableToDriver(order)) return false;
    order.claimed = true;
    order.dispatchDriver = driver.name;
    order.dispatchDriverId = driver.id;
    commitChange();
    return true;
  }

  public boolean hasActiveTrip() {
    return orders.stream()
        .anyMatch(order -> order.isClaimed() && !order.isDelivered() && isCurrentDriver(order));
  }

  public boolean isAvailableToDriver(Order order) {
    return (!order.claimed && order.dispatchDriverId.isEmpty() && order.dispatchDriver.isEmpty())
        || isCurrentDriver(order);
  }

  public boolean isCurrentDriver(Order order) {
    AdminStore.Partner driver = accounts.partner();
    if (driver == null || !driver.driver) return false;
    return order.dispatchDriverId.isEmpty()
        ? driver.name.equals(order.dispatchDriver)
        : driver.id.equals(order.dispatchDriverId);
  }

  public void pickupStop(Order order, int stop) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("pickupStop", order.number(), stop);
      return;
    }
    if (!isCurrentDriver(order)) return;
    order.pickup(stop);
    if (order.stage() == Stage.DELIVERING && order.deliveringAt == 0)
      order.deliveringAt = System.currentTimeMillis();
    commitChange();
  }

  public void finishTrip(Order order) {
    finishTrip(order, System.currentTimeMillis());
  }

  public void finishTrip(Order order, long now) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("finishTrip", order.number());
      return;
    }
    if (isCurrentDriver(order) && order.finishDelivery(now)) commitChange();
  }

  boolean startSampleComplaintWindow(long now) {
    for (Order order : orders) {
      if (order.number != 1000 || !order.isDelivered() || order.deliveredAt > 0) continue;
      order.deliveredAt = now;
      return true;
    }
    return false;
  }

  public boolean canSubmitComplaint(Order order, long now) {
    return accounts.isSignedIn()
        && accounts.role() == DemoAccounts.Role.CUSTOMER
        && orders.contains(order)
        && order.isDelivered()
        && order.complaint.isEmpty()
        && (!order.walletCharged || order.customerPhone.equals(accounts.phone()))
        && WalletComplaintService.canSubmitComplaint(order.deliveredAt, now);
  }

  public boolean submitComplaint(
      Order order, int line, String description, String photo, long now) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("submitComplaint", order.number(), line, description);
      return true;
    }
    if (!canSubmitComplaint(order, now)
        || !isRefundableLine(order, line)
        || description.trim().isEmpty()) return false;
    if (photo != null && !photo.trim().isEmpty() && order.complaintPhotos().isEmpty()) {
      order.photos.replaceComplaintPhotos(Collections.singletonList(photo.trim()));
    }
    if (!order.hasComplaintPhoto()) return false;
    order.complaint = description.trim();
    order.complaintLine = line;
    order.complainantPhone = accounts.phone();
    commitChange();
    return true;
  }

  public boolean resolveComplaint(Order order, int line, boolean approve) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("resolveComplaint", order.number(), line, approve);
      return true;
    }
    if (!accounts.isAdmin()
        || !orders.contains(order)
        || !order.isDelivered()
        || order.complaint.isEmpty()
        || order.complaintStatus != ComplaintStatus.PENDING) return false;
    if (approve) {
      if (!isRefundableLine(order, line)
          || (order.complaintLine >= 0 && order.complaintLine != line)) return false;
      order.refundLine = line;
      order.refundAmount = WalletComplaintService.calculateFullRefundAmount(order.actual(line));
      order.refundAt = System.currentTimeMillis();
    }
    order.complaintStatus = approve ? ComplaintStatus.APPROVED : ComplaintStatus.REJECTED;
    commitChange();
    return true;
  }

  private boolean isRefundableLine(Order order, int line) {
    return line >= 0
        && line < order.lineCount()
        && !order.isCancelledLine(line)
        && order.actual(line) > 0;
  }

  public static final class PayoutReceipt {
    public final String shop, reference;
    public final long time;
    public final int amount;

    PayoutReceipt(String shop, String reference, long time, int amount) {
      this.shop = shop;
      this.reference = reference;
      this.time = time;
      this.amount = amount;
    }
  }

  private final List<PayoutReceipt> payoutReceipts = new ArrayList<>();

  public List<PayoutReceipt> payoutHistory() {
    return java.util.Collections.unmodifiableList(payoutReceipts);
  }

  void writePayouts(JSONObject state) throws JSONException {
    JSONArray list = new JSONArray();
    for (PayoutReceipt receipt : payoutReceipts)
      list.put(
          new JSONObject()
              .put("shop", receipt.shop)
              .put("reference", receipt.reference)
              .put("time", receipt.time)
              .put("amount", receipt.amount));
    state.put("payoutReceipts", list);
  }

  void restorePayouts(JSONObject state) {
    payoutReceipts.clear();
    JSONArray list = state.optJSONArray("payoutReceipts");
    if (list != null)
      for (int i = 0; i < list.length(); i++) {
        JSONObject r = list.optJSONObject(i);
        if (r != null)
          payoutReceipts.add(
              new PayoutReceipt(
                  r.optString("shop"),
                  r.optString("reference"),
                  r.optLong("time"),
                  r.optInt("amount")));
      }
  }

  public static final class Payout {
    private final List<Order> pending = new ArrayList<>();
    private final List<Order> refunds = new ArrayList<>();
    private int gross, fee, refund, paid;

    public int pendingCount() {
      return pending.size();
    }

    public int paidCount() {
      return paid;
    }

    public int gross() {
      return gross;
    }

    public int fee() {
      return fee;
    }

    public int refund() {
      return refund;
    }

    public int balance() {
      return gross - fee - refund;
    }

    public boolean canPay() {
      return !pending.isEmpty() && balance() >= 0;
    }
  }

  // giữ khoản khấu trừ trong số dư chờ chi kể cả khi đơn gốc đã được chi trả
  public Map<String, Payout> payouts() {
    Map<String, Payout> summaries = new LinkedHashMap<>();
    for (Order order : orders)
      if (order.isDelivered()) {
        for (Stop stop : order.stops()) {
          if (stop.isCancelled()) continue;
          Payout summary = summaries.computeIfAbsent(stop.shop, shop -> new Payout());
          if (order.paidShops.contains(stop.shop)) summary.paid++;
          else {
            summary.pending.add(order);
            int goods = 0;
            for (int line : stop.lineIndexes()) goods += order.actual(line);
            summary.gross += goods;
            summary.fee += order.commission(goods);
          }
          int refund = order.shopRefund(stop.shop);
          if (refund > 0 && !order.refundSettled) {
            summary.refunds.add(order);
            summary.refund += refund;
          }
        }
      }
    return summaries;
  }

  public boolean recordPayout(String shop) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("recordPayout", shop);
      return true;
    }
    if (!accounts.isAdmin()) return false;
    Payout summary = payouts().get(shop);
    if (summary == null || !summary.canPay()) return false;
    payoutReceipts.add(
        0,
        new PayoutReceipt(
            shop,
            "PAY-"
                + java.util
                    .UUID
                    .randomUUID()
                    .toString()
                    .substring(0, 8)
                    .toUpperCase(java.util.Locale.ROOT),
            System.currentTimeMillis(),
            summary.balance()));
    for (Order order : summary.pending) order.paidShops.add(shop);
    for (Order order : summary.refunds) order.refundSettled = true;
    commitChange();
    return true;
  }

  // chỉ lưu đánh giá một lần khi đơn đã giao và điểm từng bên hợp lệ
  public boolean submitReview(Order order, int[] scores, String[] comments) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("submitReview", order.number(), scores, comments);
      return true;
    }
    List<Stop> active = order.activeStops();
    if (!order.delivered
        || order.isReviewed()
        || scores.length != active.size() + 1
        || comments.length != scores.length) return false;
    for (int score : scores) if (!WalletComplaintService.isValidStarScore(score)) return false;
    order.driverRating = scores[0];
    order.driverReview = comments[0];
    for (int i = 0; i < active.size(); i++) {
      Stop stop = active.get(i);
      stop.rating = scores[i + 1];
      stop.review = comments[i + 1];
    }
    commitChange();
    return true;
  }

  public int sellerReviewCount(String shop) {
    int count = 0;
    for (Order order : orders)
      if (order.delivered)
        for (Stop stop : order.stops) if (stop.rating > 0 && stop.shop.equals(shop)) count++;
    return count;
  }

  public double sellerRating(String shop) {
    int stars = 0, count = 0;
    for (Order order : orders) {
      if (!order.delivered) continue;
      for (Stop stop : order.stops) {
        if (stop.rating <= 0 || !stop.shop.equals(shop)) continue;
        stars += stop.rating;
        count++;
      }
    }
    return WalletComplaintService.calculateShopRating(stars, count);
  }

  public double driverRating() {
    int stars = 0, count = 0;
    for (Order order : orders) {
      if (!order.delivered || order.driverRating <= 0) continue;
      if (!isCurrentDriver(order)) continue;
      stars += order.driverRating;
      count++;
    }
    return WalletComplaintService.calculateDriverRating(stars, count);
  }

  public int driverReviewCount() {
    int count = 0;
    for (Order order : orders) {
      if (!order.delivered || order.driverRating <= 0) continue;
      if (!isCurrentDriver(order)) continue;
      count++;
    }
    return count;
  }

  JSONArray writeState() throws JSONException {
    JSONArray state = new JSONArray();
    for (Order order : orders) state.put(DemoOrderJson.writeOrder(order));
    return state;
  }

  void restoreState(JSONArray state) throws JSONException {
    List<Order> restored = new ArrayList<>();
    for (int i = 0; i < state.length(); i++)
      restored.add(DemoOrderJson.readOrder(state.getJSONObject(i)));
    orders.clear();
    orders.addAll(restored);
  }
}
