package com.example.grocergo.ui.customer;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;
import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.weight;

import android.app.Dialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

// hiển thị lịch sử, theo dõi, biên nhận, khiếu nại và đánh giá đơn của khách
public final class OrderScreens {
  private static final String[] TRACKING_STEPS = {
    "Đã đặt", "Đang phân đơn", "Đang chuẩn bị", "Chờ tài xế", "Đang giao", "Hoàn tất"
  };
  private static final int[] TRACKING_ICONS = {
    R.drawable.ic_order, R.drawable.ic_list, R.drawable.ic_shop,
    R.drawable.ic_clock, R.drawable.ic_truck, R.drawable.ic_check
  };
  private final MarketViews ui;
  private final DemoStore data;
  private final DemoOrders orders;
  private final MainActivity app;
  private int orderFilter;
  private Bundle complaintDraft;
  private int reviewDraftOrder = -1;
  private int[] reviewDraftScores;
  private String[] reviewDraftComments;

  public OrderScreens(MarketViews ui, DemoStore data, MainActivity app) {
    this.ui = ui;
    this.data = data;
    orders = data.orders();
    this.app = app;
  }

  public int orderFilter() {
    return orderFilter;
  }

  public void setOrderFilter(int index) {
    orderFilter = index;
  }

  public void showOrders() {
    RadioGroup filters = get(app.screen(), R.id.filters);
    LinearLayout items = get(app.screen(), R.id.items);
    filters.check(filters.getChildAt(orderFilter).getId());
    filters.setOnCheckedChangeListener(
        (group, id) -> {
          if (id == View.NO_ID) return;
          orderFilter = group.indexOfChild(group.findViewById(id));
          showOrderHistory(items, filters);
        });
    showOrderHistory(items, filters);
  }

  // đổi phần kết quả khi lọc, giữ thanh lọc ở vị trí hiện tại
  private void showOrderHistory(LinearLayout items, RadioGroup filters) {
    items.removeAllViews();
    for (Order order : orders.customerHistory()) {
      Stage stage = order.stage();
      boolean cancelled = stage == Stage.CANCELLED;
      if (orderFilter == 1 && (order.isDelivered() || cancelled)) continue;
      if (orderFilter == 2 && !order.isDelivered()) continue;
      if (orderFilter == 3 && !cancelled) continue;
      addOrderHistoryCard(items, order, stage);
    }
    if (items.getChildCount() == 0) {
      if (orderFilter == 0)
        ui.emptyState(
            items,
            R.drawable.ic_order,
            "Chưa có đơn hàng",
            "Bạn có thể xem lại đơn sau khi đặt món.",
            "Đi chợ",
            app::shop);
      else
        ui.emptyState(
            items,
            R.drawable.ic_order,
            "Chưa có đơn ở trạng thái này",
            "Chọn một trạng thái khác hoặc xem toàn bộ đơn.",
            "Xem tất cả",
            () -> filters.check(R.id.filter_all_orders));
    }
  }

  private void addOrderHistoryCard(LinearLayout items, Order order, Stage stage) {
    boolean cancelled = stage == Stage.CANCELLED;
    int activeLines = 0;
    for (Stop stop : order.activeStops()) activeLines += stop.lineIndexes().size();
    View card = ui.inflate(R.layout.view_order_history, items);
    text(card, R.id.label, "Đơn " + order.code());
    text(
        card,
        R.id.note,
        cancelled ? "Không thu tiền" : activeLines + " dòng món · " + money(order.total()));
    text(
        card, R.id.order_status, cancelled ? "Đã hủy" : TRACKING_STEPS[trackingStep(order, stage)]);
    card.setOnClickListener(v -> app.openOrder(order.number(), TRACKING));
    ui.append(items, card, items.getChildCount() == 0 ? 0 : 12);
  }

  public void showTracking(Order order) {
    Stage stage = order.stage();
    showOrderProgress(order, stage);
    if (stage != Stage.CANCELLED) showShipment(order, stage);
    showTrackingActions(order, stage);
    showTrackedItems(order, stage);
    showDeliveryPhoto(get(app.screen(), R.id.items), order);

    LinearLayout totals = ui.card(get(app.screen(), R.id.totals));
    if (stage == Stage.CANCELLED) {
      ui.price(totals, "Tổng thực thu ", 0, true);
      ui.price(totals, "Trả về ví ", order.hold(), false);
    } else {
      ui.price(totals, order.allReady() ? "Tổng sau cân" : "Tổng ước tính", order.total(), true);
      if (!order.allReady() && order.exceedsHold()) {
        ui.note(totals, "Tổng dự kiến vượt khoản tạm giữ . Đơn đang chờ xử lý.");
      }
      ui.note(totals, "Nếu hết hàng: " + order.stockOption() + ".");
    }
  }

  private void showOrderProgress(Order order, Stage stage) {
    LinearLayout progress = get(app.screen(), R.id.progress);
    LinearLayout header = ui.card(progress);
    ui.title(header, "Đơn " + order.code());
    ui.badge(
        header, stage == Stage.CANCELLED ? "Đã hủy" : TRACKING_STEPS[trackingStep(order, stage)]);
    if (order.isDelivered() && order.deliveredAt > 0)
      ui.note(header, "Giao lúc " + eventTime(order.deliveredAt));
    if (stage == Stage.CANCELLED) return;
    LinearLayout timeline = new LinearLayout(app);
    timeline.setOrientation(LinearLayout.VERTICAL);
    ui.append(progress, timeline, 9);
    if (order.isDelivered()) {
      timeline.setVisibility(View.GONE);
      ui.button(
          header,
          "Xem hành trình đơn ▾",
          () ->
              timeline.setVisibility(
                  timeline.getVisibility() == View.GONE ? View.VISIBLE : View.GONE),
          true);
    }
    long[] times = {
      order.placedAt,
      order.dispatchedAt,
      order.preparingAt,
      order.readyAt,
      order.deliveringAt,
      order.deliveredAt
    };
    int current = trackingStep(order, stage);

    LinearLayout processingCard = ui.card(timeline);
    ((LinearLayout.LayoutParams) processingCard.getLayoutParams()).topMargin = 0;
    processingCard.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
    ui.title(processingCard, "Xử lý đơn hàng");
    addTrackingRow(processingCard, 0, 1, current, times);
    addTrackingRow(processingCard, 2, 3, current, times);

    LinearLayout deliveryCard = ui.card(timeline);
    deliveryCard.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
    ui.title(deliveryCard, "Giao hàng");
    addTrackingRow(deliveryCard, 4, 5, current, times);
  }

  private void addTrackingRow(
      LinearLayout groupCard, int firstStep, int secondStep, int current, long[] times) {
    LinearLayout row = ui.row(groupCard, 8);
    row.addView(buildTrackingStepCard(firstStep, current, times[firstStep], true));
    row.addView(buildTrackingStepCard(secondStep, current, times[secondStep], false));
  }

  private LinearLayout buildTrackingStepCard(
      int stepIndex, int current, long eventAt, boolean isLeft) {
    boolean completed = stepIndex < current || (current == TRACKING_STEPS.length - 1 && stepIndex == current);
    boolean isCurrent = stepIndex == current && !completed;

    LinearLayout card = new LinearLayout(app);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(ui.dp(10), ui.dp(9), ui.dp(10), ui.dp(9));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1f);
    if (isLeft) lp.setMarginEnd(ui.dp(4));
    else lp.setMarginStart(ui.dp(4));
    card.setLayoutParams(lp);

    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
    bg.setCornerRadius(ui.dp(10));
    if (isCurrent) {
      bg.setColor(ui.color(R.color.paper));
      bg.setStroke(ui.dp(2), ui.color(R.color.forest));
    } else if (completed) {
      bg.setColor(ui.color(R.color.mint));
      bg.setStroke(ui.dp(1), 0xFFC8DFC9);
    } else {
      bg.setColor(0xFFF5F6F4);
      bg.setStroke(ui.dp(1), 0xFFE2E7E1);
    }
    card.setBackground(bg);

    LinearLayout top = new LinearLayout(app);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(android.view.Gravity.CENTER_VERTICAL);

    android.widget.FrameLayout iconCircle = new android.widget.FrameLayout(app);
    android.graphics.drawable.GradientDrawable circle =
        new android.graphics.drawable.GradientDrawable();
    circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
    circle.setColor(completed ? 0xFFD6ECD9 : isCurrent ? ui.color(R.color.mint) : 0xFFE9ECE8);
    iconCircle.setBackground(circle);
    ImageView icon = new ImageView(app);
    icon.setImageResource(completed ? R.drawable.ic_check : TRACKING_ICONS[stepIndex]);
    icon.setColorFilter(ui.color(completed || isCurrent ? R.color.forest : R.color.muted));
    android.widget.FrameLayout.LayoutParams iconLp =
        new android.widget.FrameLayout.LayoutParams(ui.dp(15), ui.dp(15), android.view.Gravity.CENTER);
    iconCircle.addView(icon, iconLp);
    top.addView(iconCircle, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));

    android.widget.TextView statusBadge = new android.widget.TextView(app);
    statusBadge.setTextSize(11);
    statusBadge.setSingleLine(true);
    if (completed) {
      statusBadge.setText("Đã xong");
      statusBadge.setTextColor(ui.color(R.color.leaf_green));
      statusBadge.setTypeface(null, android.graphics.Typeface.BOLD);
    } else if (isCurrent) {
      statusBadge.setText("Hiện tại");
      statusBadge.setTextColor(ui.color(R.color.forest));
      statusBadge.setTypeface(null, android.graphics.Typeface.BOLD);
    } else {
      statusBadge.setText("Chờ xử lý");
      statusBadge.setTextColor(ui.color(R.color.muted));
    }
    LinearLayout.LayoutParams badgeLp =
        new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    badgeLp.setMarginStart(ui.dp(6));
    statusBadge.setGravity(android.view.Gravity.END);
    top.addView(statusBadge, badgeLp);
    card.addView(top);

    android.widget.TextView title = new android.widget.TextView(app);
    title.setText(TRACKING_STEPS[stepIndex]);
    title.setTextSize(13);
    title.setTypeface(null, android.graphics.Typeface.BOLD);
    title.setTextColor(ui.color(isCurrent ? R.color.forest : completed ? R.color.ink : R.color.muted));
    LinearLayout.LayoutParams titleLp =
        new LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
    titleLp.topMargin = ui.dp(6);
    card.addView(title, titleLp);

    if (eventAt > 0) {
      android.widget.TextView timeView = new android.widget.TextView(app);
      timeView.setText(eventTime(eventAt));
      timeView.setTextSize(11);
      timeView.setTextColor(ui.color(completed || isCurrent ? R.color.forest : R.color.muted));
      LinearLayout.LayoutParams timeLp =
          new LinearLayout.LayoutParams(
              android.view.ViewGroup.LayoutParams.MATCH_PARENT,
              android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
      timeLp.topMargin = ui.dp(2);
      card.addView(timeView, timeLp);
    }
    return card;
  }

  private String eventTime(long time) {
    return new java.text.SimpleDateFormat("HH:mm · dd/MM", java.util.Locale.forLanguageTag("vi-VN"))
        .format(new java.util.Date(time));
  }

  // ánh xạ trạng thái đơn sang chặng đang hiển thị trên thanh tiến trình
  private int trackingStep(Order order, Stage stage) {
    switch (stage) {
      case PLACED:
        return 0;
      case DISPATCHING:
        return 1;
      case PREPARING:
        return order.allReady() ? 3 : 2;
      case COLLECTING:
      case DELIVERING:
        return 4;
      case DELIVERED:
        return 5;
      default:
        return 0;
    }
  }

  private void showShipment(Order order, Stage stage) {
    LinearLayout delivery = ui.card(get(app.screen(), R.id.shipment));
    ui.title(delivery, "Giao đến");
    ui.body(delivery, order.address().street);
    ui.note(delivery, order.window());
    if (!order.driverName().isEmpty()) ui.note(delivery, "Tài xế: " + order.driverName());
    String phone = data.admin().contactPhone(order.dispatchDriverId);
    if ((stage == Stage.COLLECTING || stage == Stage.DELIVERING) && !phone.isEmpty()) {
      ui.button(
          delivery,
          "Gọi tài xế",
          () -> {
            android.content.Intent dial =
                new android.content.Intent(
                    android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + phone));
            if (dial.resolveActivity(app.getPackageManager()) != null) app.startActivity(dial);
            else
              android.widget.Toast.makeText(
                      app, "Thiết bị không có ứng dụng gọi điện", android.widget.Toast.LENGTH_SHORT)
                  .show();
          },
          true);
    }
  }

  // chọn thao tác khách có thể dùng tùy theo trạng thái đơn
  private void showTrackingActions(Order order, Stage stage) {
    LinearLayout tools = get(app.screen(), R.id.tools);
    if (order.isDelivered()) {
      ui.button(
          tools, order.isReviewed() ? "Xem đánh giá" : "Đánh giá đơn", () -> app.navigate(REVIEW));
      LinearLayout row = ui.row(tools, 4);
      ui.smallAction(row, "Biên nhận", () -> app.navigate(RECEIPT));
      ui.smallAction(
          row,
          order.complaint().isEmpty() ? "Gửi khiếu nại" : "Xem khiếu nại",
          () -> app.navigate(COMPLAINT));
    } else if (stage == Stage.PLACED && orders.canCancelOrder(order)) {
      ui.button(
          tools,
          "Hủy đơn",
          () ->
              new android.app.AlertDialog.Builder(app)
                  .setTitle("Hủy đơn " + order.code() + "?")
                  .setMessage("Đơn sẽ dừng và " + money(order.hold()) + " tạm giữ được trả về ví .")
                  .setNegativeButton("Giữ đơn", null)
                  .setPositiveButton(
                      "Hủy đơn",
                      (dialog, which) -> {
                        if (orders.cancelOrder(order)) app.refresh();
                      })
                  .show(),
          true);
    } else if (stage == Stage.CANCELLED) {
      ui.link(
          tools,
          "Đối chiếu khoản tạm giữ",
          "Xem số tiền được giải phóng khi đơn hủy",
          R.drawable.ic_order,
          () -> app.navigate(RECEIPT));
    }
  }

  private void showTrackedItems(Order order, Stage stage) {
    LinearLayout items = get(app.screen(), R.id.items);
    ui.heading(items, "Từng món trong đơn", "", null);
    for (Stop stop : order.stops()) {
      LinearLayout card = ui.card(items);
      boolean stopCancelled = stop.isCancelled();
      ui.heading(
          card,
          stop.shop,
          stopCancelled
              ? stop.statusLabel()
              : order.isDelivered()
                  ? "Đã giao"
                  : stage == Stage.DELIVERING ? "Đang giao" : stop.statusLabel(),
          null);
      if (stopCancelled) {
        for (int index : stop.lineIndexes()) {
          if (index != stop.lineIndexes().get(0)) ui.divider(card);
          Line line = order.line(index);
          ui.body(card, line.product().name + " · " + line.describe(0));
          ui.note(card, "Đơn con đã hủy");
        }
        continue;
      }
      boolean published = stop.isReady();
      List<Integer> indexes = stop.lineIndexes();
      for (int index : indexes) {
        if (index != indexes.get(0)) ui.divider(card);
        Line line = order.line(index);
        if (line.fixedWeight()) {
          ui.orderFood(card, order, index, published);
          if (published) showScalePhoto(card, order, index);
        } else {
          int grams = order.weighedGrams(index);
          String status = "";
          if (published) status = line.validWeight(grams) ? "Trong mức tự duyệt" : "Số cân đã chốt";
          else if (grams > 0 && !line.validWeight(grams)) status = "Cân lệch quá 10% · Chờ xử lý";
          weightComparison(card, order, index, published ? grams : 0, status);
        }
        if (order.changedShop(index)) ui.note(card, "Đã chuyển sạp cho " + line.product().name);
      }
    }
    LinearLayout pending = null;
    for (int i = 0; i < order.lineCount(); i++) {
      if (order.isCancelledLine(i) || !order.assignedShop(i).isEmpty()) continue;
      if (pending == null) {
        pending = ui.card(items);
        ui.title(pending, "Món chờ ghép sạp");
      }
      ui.food(pending, order.line(i));
    }
    showDroppedItems(items, order);
  }

  private void showDroppedItems(LinearLayout items, Order order) {
    LinearLayout dropped = null;
    boolean cancelled = order.cancelledByCustomer() || order.cancelledByAdmin();
    for (int i = 0; i < order.lineCount(); i++) {
      if (!order.isCancelledLine(i)) continue;
      if (dropped == null) {
        dropped = ui.card(items);
        ui.title(dropped, cancelled ? "Món trong đơn đã hủy" : "Món đã bỏ");
      }
      Line line = order.line(i);
      ui.body(dropped, line.product().name + " · " + line.describe(0));
      if (!cancelled)
        ui.note(
            dropped,
            order.assignedShop(i).isEmpty()
                ? "Không ghép được vào 3 điểm lấy."
                : "Gian hàng hết món.");
    }
  }

  // đối chiếu khối lượng lúc đặt với số cân và giá sạp đã chốt
  private void weightComparison(
      LinearLayout target, Order order, int index, int grams, String status) {
    Line line = order.line(index);
    Product item = line.product();
    boolean weighed = grams > 0;
    View comparison = ui.inflate(R.layout.view_weight_comparison, target);
    MarketViews.<ImageView>get(comparison, R.id.photo).setImageResource(item.image);
    text(comparison, R.id.label, item.name);
    String note = line.preparationNote();
    text(comparison, R.id.note, note.isEmpty() ? "" : "Ghi chú: " + note);
    visible(get(comparison, R.id.note), !note.isEmpty());
    text(comparison, R.id.ordered_weight, weight(line.grams()));
    text(comparison, R.id.ordered_amount, money(line.price()));
    text(comparison, R.id.weighed_weight, weighed ? weight(grams) : "Chờ sạp chốt");
    visible(get(comparison, R.id.weighed_amount), weighed);
    visible(get(comparison, R.id.weight_difference), weighed);
    if (weighed) {
      int actual = order.actual(index);
      int weightChange = grams - line.grams();
      int priceChange = actual - line.price();
      String weightText =
          weightChange == 0
              ? "Giữ nguyên khối lượng"
              : (weightChange > 0 ? "Tăng " : "Giảm ") + weight(Math.abs(weightChange));
      String priceText =
          priceChange == 0
              ? "Giữ nguyên giá"
              : "Chênh " + (priceChange > 0 ? "+" : "−") + money(Math.abs(priceChange));
      text(comparison, R.id.weighed_amount, money(actual));
      text(comparison, R.id.weight_difference, weightText + " · " + priceText);
    }
    boolean legacyPhoto =
        weighed && order.hasScalePhoto(index) && order.scalePhoto(index).isEmpty();
    text(comparison, R.id.weight_status, legacyPhoto ? status + " · Có ảnh cân " : status);
    visible(get(comparison, R.id.weight_status), !status.isEmpty());
    ui.append(target, comparison, 10);
    if (weighed) OrderPhotos.showList(ui, target, order.scalePhotos(index), "Ảnh cân " + item.name);
  }

  private void showScalePhoto(LinearLayout target, Order order, int index) {
    List<String> photos = order.scalePhotos(index);
    if (photos.isEmpty() && order.hasScalePhoto(index)) ui.badge(target, "Có ảnh cân ");
    else OrderPhotos.showList(ui, target, photos, "Ảnh cân " + order.line(index).product().name);
  }

  public void showReceipt(Order order) {
    Quote quote = order.currentQuote();
    int total = order.total();
    boolean cancelled = order.stage() == Stage.CANCELLED;
    LinearLayout hero = get(app.screen(), R.id.hero);
    ui.hero(
        hero,
        "Biên nhận " + order.code(),
        cancelled ? "Đơn hủy · Không thu tiền" : money(total),
        cancelled
            ? "Toàn bộ khoản tạm giữ  được giải phóng."
            : "Thanh toán  bằng " + order.paymentLabel() + ".",
        R.drawable.ic_order);
    if (order.isDelivered()) ui.button(hero, "Mua lại", () -> reorder(order), true);
    LinearLayout items = get(app.screen(), R.id.items);
    if (!cancelled) showReceiptItems(ui.card(items), order);
    showDroppedItems(items, order);
    showDeliveryPhoto(items, order);

    LinearLayout totals = ui.card(get(app.screen(), R.id.totals));
    if (!cancelled) {
      ui.price(totals, "Tiền hàng", total - quote.delivery, false);
      ui.price(totals, "Phí giao", quote.delivery, false);
      ui.divider(totals);
    }
    ui.price(totals, "Tổng thực thu ", total, true);
    if (order.refundAmount() > 0) {
      ui.price(totals, "Đã duyệt hoàn ", order.refundAmount(), false);
      ui.price(totals, "Còn lại sau hoàn", total - order.refundAmount(), true);
    }
    ui.price(totals, "Khoản tạm giữ ", order.hold(), false);
    ui.price(totals, "Trả về ví ", Math.max(0, order.hold() - total), false);
  }

  private void showDeliveryPhoto(LinearLayout target, Order order) {
    if (!order.isDelivered() || !order.hasDeliveryPhoto()) return;
    LinearLayout card = ui.card(target);
    ui.title(card, "Ảnh bàn giao");
    OrderPhotos.showList(ui, card, order.handoverPhotos(), "Ảnh bàn giao của tài xế");
  }

  private void showReceiptItems(LinearLayout items, Order order) {
    ui.title(items, "Tiền hàng sau cân");
    boolean first = true;
    for (int i = 0; i < order.lineCount(); i++) {
      if (order.isCancelledLine(i)) continue;
      if (!first) ui.divider(items);
      first = false;
      Line line = order.line(i);
      if (line.fixedWeight()) {
        ui.orderFood(items, order, i, true);
        showScalePhoto(items, order, i);
      } else weightComparison(items, order, i, order.weighedGrams(i), "Đã đối chiếu sau cân");
    }
  }

  // cho chọn lại các món đã giao và báo giá theo danh mục hiện tại
  private void reorder(Order order) {
    View panel = ui.inflate(R.layout.view_reorder, null);
    text(panel, R.id.reorder_order, "Đơn " + order.code() + " · Giá danh mục hiện tại");
    LinearLayout items = get(panel, R.id.reorder_items);
    Button add = get(panel, R.id.reorder_add);
    List<Line> selected = new ArrayList<>();
    Runnable update = () -> updateReorderSummary(panel, add, selected);
    for (int i = 0; i < order.lineCount(); i++) {
      if (order.isCancelledLine(i)) continue;
      ui.listRow(items, reorderRow(items, order.line(i), selected, update));
    }
    if (items.getChildCount() == 0) ui.note(items, "Đơn này không có món đã giao để mua lại.");
    update.run();
    Dialog dialog = ui.showBottomSheet(panel, "Mua lại đơn " + order.code());
    get(panel, R.id.reorder_close).setOnClickListener(v -> dialog.dismiss());
    add.setOnClickListener(
        v -> {
          int added = data.addAll(selected);
          dialog.dismiss();
          if (added > 0) app.cart();
        });
  }

  private View reorderRow(LinearLayout items, Line original, List<Line> selected, Runnable update) {
    int quantity = Math.min(original.quantity(), data.cartRoom(original.productId));
    boolean deliverable = data.estimatedPrice(original.productId) > 0;
    boolean canAdd = deliverable && quantity > 0;
    Line choice = data.cartLine(original, canAdd ? quantity : original.quantity());
    View row = ui.inflate(R.layout.view_reorder_item, items);
    LinearLayout detail = get(row, R.id.reorder_item_detail);
    ui.food(detail, choice);

    String limit =
        !deliverable
            ? "Chưa giao được món này tại địa chỉ đã chọn."
            : canAdd
                ? (quantity < original.quantity()
                    ? "Giỏ còn chỗ cho " + choice.describe(0) + "."
                    : "")
                : "Giỏ đã đủ số lượng cho món này.";
    if (!limit.isEmpty()) ui.note(detail, limit);
    CheckBox check = get(row, R.id.reorder_selected);
    check.setContentDescription(
        choice.product().name
            + ", "
            + choice.describe(0)
            + ", "
            + money(choice.price())
            + (limit.isEmpty() ? "" : ". " + limit));
    check.setEnabled(canAdd);
    if (canAdd) {
      selected.add(choice);
      check.setChecked(true);
      check.setOnCheckedChangeListener(
          (button, checked) -> {
            if (checked) selected.add(choice);
            else selected.remove(choice);
            update.run();
          });
      row.setOnClickListener(v -> check.toggle());
    }
    return row;
  }

  private void updateReorderSummary(View panel, Button add, List<Line> selected) {
    int total = 0;
    Map<Integer, Integer> quantities = new HashMap<>();
    boolean overLimit = false;
    for (Line line : selected) {
      total += line.price();
      int count = quantities.merge(line.productId, line.quantity(), Integer::sum);
      if (count > data.cartRoom(line.productId)) overLimit = true;
    }
    text(
        panel,
        R.id.reorder_total,
        overLimit
            ? "Vui lòng bỏ chọn bớt dòng món trùng để vừa giỏ."
            : "Tiền món · " + money(total));
    add.setEnabled(!selected.isEmpty() && !overLimit);
    add.setText(selected.isEmpty() ? "Thêm vào giỏ" : "Thêm " + selected.size() + " món vào giỏ");
  }

  public Bundle complaintDraft() {
    return complaintDraft;
  }

  public void restoreComplaintDraft(Bundle draft) {
    complaintDraft = draft;
  }

  public void setComplaintPhoto(Order order, String source) {
    draftFor(order).putString("photo", source);
  }

  private Bundle draftFor(Order order) {
    if (complaintDraft == null || complaintDraft.getInt("order") != order.number()) {
      complaintDraft = new Bundle();
      complaintDraft.putInt("order", order.number());
    }
    return complaintDraft;
  }

  public void showComplaint(Order order) {
    boolean submitted = !order.complaint().isEmpty();
    ui.hero(
        get(app.screen(), R.id.hero),
        "Đơn " + order.code(),
        submitted ? "Đã gửi khiếu nại" : "Báo vấn đề về đơn",
        submitted ? order.complaintStatusLabel() : "Gửi trong 2 giờ kể từ khi nhận hàng.",
        R.drawable.ic_chat);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    if (submitted) {
      if (order.complaintLine >= 0 && order.complaintLine < order.lineCount())
        ui.food(card, order.line(order.complaintLine));
      ui.body(card, order.complaint());
      if (!order.complaintPhotos().isEmpty()) {
        OrderPhotos.showList(ui, card, order.complaintPhotos(), "Ảnh khiếu nại");
      } else if (order.hasComplaintPhoto()) {
        ui.badge(card, "Có ảnh ");
      }
      if (order.refundAmount() > 0)
        ui.price(card, "Khoản hoàn đã duyệt", order.refundAmount(), true);
      return;
    }
    if (!orders.canSubmitComplaint(order, System.currentTimeMillis())) {
      ui.note(
          card,
          order.deliveredAt > 0
              ? "Đơn đã qua thời hạn gửi khiếu nại hoặc không thuộc tài khoản này."
              : "Đơn chưa có thời điểm bàn giao để mở khiếu nại.");
      return;
    }
    complaintForm(card, order, draftFor(order));
  }

  private void complaintForm(LinearLayout card, Order order, Bundle draft) {
    List<Integer> lines = new ArrayList<>();
    List<String> labels = new ArrayList<>();
    for (int i = 0; i < order.lineCount(); i++)
      if (!order.isCancelledLine(i)) {
        lines.add(i);
        labels.add(order.line(i).product().name + " · " + order.assignedShop(i));
      }
    if (lines.isEmpty()) return;
    if (lines.size() == 1) draft.putInt("line", lines.get(0));
    String[] reasons = {"Thiếu món", "Sai món", "Dập nát"};
    Button item = ui.button(card, "Chọn món cần khiếu nại", () -> {}, true);
    Button reason = ui.button(card, "Chọn lý do", () -> {}, true);
    Field note =
        ui.field(
            card,
            "Mô tả",
            draft.getString("note", ""),
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            160,
            true);
    List<String> attachedPhotos = order.complaintPhotos();
    ui.title(
        card,
        "Ảnh minh chứng ("
            + attachedPhotos.size()
            + "/"
            + com.example.grocergo.service.ImageCategory.COMPLAINT.maxCount()
            + ")");
    if (attachedPhotos.isEmpty()) {
      ui.button(card, "Chụp hoặc chọn ảnh", () -> app.chooseComplaintPhotos(false), true);
    } else {
      if (attachedPhotos.size() < com.example.grocergo.service.ImageCategory.COMPLAINT.maxCount()) {
        ui.button(card, "Thêm ảnh", () -> app.chooseComplaintPhotos(false), true);
      }
      ui.button(card, "Thay ảnh", () -> app.chooseComplaintPhotos(true), true);
    }
    boolean[] readable = {false};
    Button send =
        ui.button(
            app.actionFooter(),
            "Gửi khiếu nại",
            () -> {
              int selectedReason = draft.getInt("reason", -1);
              if (selectedReason >= 0
                  && orders.submitComplaint(
                      order,
                      draft.getInt("line", -1),
                      reasons[selectedReason] + " · " + note.value(),
                      "",
                      System.currentTimeMillis())) complaintDraft = null;
              app.refresh();
            });
    Runnable update =
        () -> {
          int selected = lines.indexOf(draft.getInt("line", -1));
          int selectedReason = draft.getInt("reason", -1);
          item.setText(selected < 0 ? "Chọn món cần khiếu nại" : labels.get(selected));
          reason.setText(selectedReason < 0 ? "Chọn lý do" : reasons[selectedReason]);
          send.setEnabled(
              selected >= 0 && selectedReason >= 0 && !note.value().isEmpty() && readable[0]);
        };
    item.setOnClickListener(
        v ->
            ui.pick(
                "Món gặp vấn đề",
                labels.toArray(new String[0]),
                lines.indexOf(draft.getInt("line", -1)),
                index -> {
                  draft.putInt("line", lines.get(index));
                  update.run();
                }));
    reason.setOnClickListener(
        v ->
            ui.pick(
                "Lý do khiếu nại",
                reasons,
                draft.getInt("reason", -1),
                index -> {
                  draft.putInt("reason", index);
                  update.run();
                }));
    ui.watch(
        note.entry,
        value -> {
          draft.putString("note", value);
          update.run();
        });
    OrderPhotos.showList(
        ui,
        card,
        attachedPhotos,
        "Ảnh khiếu nại",
        ok -> {
          readable[0] = ok;
          update.run();
        });
    update.run();
  }

  public void showReview(Order order) {
    LinearLayout list = get(app.screen(), R.id.items);
    if (!order.isDelivered()) {
      ui.note(ui.card(list), "Bạn có thể đánh giá sau khi đơn hoàn tất.");
      return;
    }
    ui.hero(
        get(app.screen(), R.id.hero),
        "Đơn " + order.code(),
        order.isReviewed() ? "Đã gửi đánh giá" : "Chấm điểm đơn hàng",
        order.isReviewed() ? "Điểm sao và nhận xét đã lưu." : "Chọn sao cho tài xế và từng sạp.",
        R.drawable.ic_star);
    if (order.isReviewed()) {
      reviewDraftOrder = -1;
      showSavedReview(
          list,
          "Tài xế",
          order.driverRating(),
          order.driverReview(),
          order.photos().reviewPhotos(-1));
      List<Stop> allStops = order.stops();
      for (int i = 0; i < allStops.size(); i++) {
        Stop stop = allStops.get(i);
        if (stop.isCancelled()) continue;
        showSavedReview(
            list, stop.shop, stop.rating(), stop.review(), order.photos().reviewPhotos(i));
      }
      return;
    }
    List<Stop> stops = order.activeStops();
    if (reviewDraftOrder != order.number()
        || reviewDraftScores == null
        || reviewDraftScores.length != stops.size() + 1) {
      reviewDraftOrder = order.number();
      reviewDraftScores = new int[stops.size() + 1];
      reviewDraftComments = new String[stops.size() + 1];
      java.util.Arrays.fill(reviewDraftComments, "");
    }
    int[] scores = reviewDraftScores;
    String[] draftComments = reviewDraftComments;
    Field[] comments = new Field[scores.length];
    Button save =
        ui.button(
            app.actionFooter(),
            "Gửi đánh giá",
            () -> {
              String[] remarks = new String[comments.length];
              for (int i = 0; i < comments.length; i++) remarks[i] = comments[i].value();
              if (orders.submitReview(order, scores, remarks)) {
                reviewDraftOrder = -1;
                app.refresh();
              }
            });
    save.setEnabled(false);
    setReviewScore(scores, 0, scores[0], save);
    comments[0] =
        reviewFields(
            list,
            "Tài xế",
            order,
            -1,
            scores[0],
            draftComments[0],
            text -> draftComments[0] = text,
            value -> setReviewScore(scores, 0, value, save));
    List<Stop> allStops = order.stops();
    for (int i = 0; i < stops.size(); i++) {
      int index = i + 1;
      int stopIndex = allStops.indexOf(stops.get(i));
      comments[index] =
          reviewFields(
              list,
              stops.get(i).shop,
              order,
              stopIndex,
              scores[index],
              draftComments[index],
              text -> draftComments[index] = text,
              value -> setReviewScore(scores, index, value, save));
    }
  }

  private void showSavedReview(
      LinearLayout list, String title, int score, String comment, List<String> photos) {
    LinearLayout card = ui.card(list);
    ui.title(card, title);
    ui.note(card, score == 0 ? "Chưa chấm sao" : score + "/5 sao");
    if (!comment.isEmpty()) ui.body(card, comment);
    if (photos != null && !photos.isEmpty()) {
      OrderPhotos.showList(ui, card, photos, "Ảnh đánh giá · " + title);
    }
  }

  private void setReviewScore(int[] scores, int index, int value, Button save) {
    if (value > 0) scores[index] = value;
    for (int score : scores) if (score == 0) return;
    save.setEnabled(true);
  }

  private Field reviewFields(
      LinearLayout list,
      String title,
      Order order,
      int targetIndex,
      int initialScore,
      String initialComment,
      java.util.function.Consumer<String> onCommentChange,
      IntConsumer choose) {
    LinearLayout card = ui.card(list);
    ui.title(card, title);
    LinearLayout row = ui.row(card, 5);
    ImageButton[] stars = new ImageButton[5];
    for (int i = 0; i < stars.length; i++) {
      int score = i + 1;
      stars[i] =
          ui.icon(
              row,
              R.drawable.ic_star,
              score + " sao cho " + title,
              () -> {
                choose.accept(score);
                for (int j = 0; j < stars.length; j++) {
                  boolean filled = j < score;
                  stars[j].setSelected(j == score - 1);
                  stars[j].setBackgroundResource(
                      filled ? R.drawable.bg_forest_pill : R.drawable.bg_light_pill);
                  ui.tint(stars[j], filled ? Color.WHITE : ui.color(R.color.ink));
                }
              });
      if (initialScore > 0) {
        boolean filled = i < initialScore;
        stars[i].setSelected(i == initialScore - 1);
        stars[i].setBackgroundResource(
            filled ? R.drawable.bg_forest_pill : R.drawable.bg_light_pill);
        ui.tint(stars[i], filled ? Color.WHITE : ui.color(R.color.ink));
      }
      LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, ui.dp(48), 1);
      size.setMarginEnd(ui.dp(3));
      row.addView(stars[i], size);
    }
    Field commentField =
        ui.field(
            card, "Nhận xét (tùy chọn)", initialComment, InputType.TYPE_CLASS_TEXT, 140, false);
    ui.watch(commentField.entry, onCommentChange);
    List<String> attached = order.photos().reviewPhotos(targetIndex);
    int maxPhotos = com.example.grocergo.service.ImageCategory.REVIEW.maxCount();
    ui.body(card, "Ảnh đính kèm (" + attached.size() + "/" + maxPhotos + ")");
    if (!attached.isEmpty()) {
      OrderPhotos.showEditableThumbnails(
          ui,
          card,
          attached,
          "Ảnh đánh giá · " + title,
          removeIdx -> app.removeReviewPhoto(order, targetIndex, removeIdx));
    }
    if (attached.size() < maxPhotos) {
      ui.button(
          card,
          attached.isEmpty() ? "Chọn ảnh từ thư viện" : "Thêm ảnh từ thư viện",
          () -> app.chooseReviewPhotos(targetIndex),
          true);
    }
    return commentField;
  }
}
