package com.example.grocergo.ui.driver;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.get;
import static com.example.grocergo.util.Formatters.money;

import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.ArrayList;
import java.util.List;

// dựng các màn nhận chuyến, lấy hàng, bàn giao và lịch sử của tài xế
public final class DriverScreens {
  private final MarketViews ui;
  private final DemoStore data;
  private final DemoOrders orders;
  private final MainActivity app;
  private String[] profileDraft;
  private boolean incomeMode;

  public String[] profileDraft() {
    return profileDraft;
  }

  public void restoreProfileDraft(String[] values) {
    profileDraft = values;
  }

  public void setProfilePhoto(String source) {
    if (profileDraft == null) profileDraft = data.driverFullProfile();
    profileDraft[3] = source;
  }

  public void clearProfileDraft() {
    profileDraft = null;
  }

  public DriverScreens(MarketViews ui, DemoStore data, MainActivity app) {
    this.ui = ui;
    this.data = data;
    orders = data.orders();
    this.app = app;
  }

  public static String formatRatingSummary(double rating, int reviewCount) {
    return reviewCount <= 0
        ? "Chưa có đánh giá"
        : "★ "
            + String.format(java.util.Locale.ROOT, "%.1f", rating)
            + " / 5 · "
            + reviewCount
            + " lượt";
  }

  public void showProfile() {
    if (profileDraft == null) profileDraft = data.driverFullProfile();
    String[] saved = data.driverFullProfile();
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, "Thông tin tài xế");
    ui.avatarHeader(card, profileDraft[3], () -> app.chooseProfileAsset(ImageCategory.AVATAR));
    ui.note(card, "Hồ sơ đã được quản trị viên duyệt");
    ui.body(card, formatRatingSummary(orders.driverRating(), orders.driverReviewCount()));
    String[] labels = {"Tên tài xế", "Biển số", "Phương tiện"};
    MarketViews.Field[] fields = new MarketViews.Field[3];
    for (int i = 0; i < 3; i++)
      fields[i] =
          ui.field(
              card, labels[i], profileDraft[i], android.text.InputType.TYPE_CLASS_TEXT, 100, false);
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu thay đổi",
            () -> {
              data.saveDriverProfile(profileDraft.clone());
              if (!com.example.grocergo.data.RemoteActions.enabled()) {
                profileDraft = null;
                app.navigate(DRIVER);
              }
            });
    Runnable validate =
        () -> {
          boolean valid = true;
          for (int i = 0; i < 3; i++) {
            profileDraft[i] = fields[i].value();
            valid &= !profileDraft[i].isEmpty();
          }
          save.setEnabled(valid && !java.util.Arrays.equals(saved, profileDraft));
        };
    for (MarketViews.Field field : fields) ui.watch(field.entry, value -> validate.run());
    ui.button(
        card,
        "Hủy",
        () -> {
          profileDraft = null;
          app.navigate(DRIVER);
        },
        true);
    validate.run();
  }

  public void showTrips() {
    String connection = com.example.grocergo.data.RemoteActions.connectionMessage();
    if (!connection.isEmpty()) ui.note(get(app.screen(), R.id.hero), connection);
    android.widget.ScrollView scroll = app.screen().findViewById(R.id.page_scroll);
    if (scroll != null) {
      final float[] start = {-1};
      scroll.setOnTouchListener(
          (view, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN)
              start[0] = scroll.getScrollY() == 0 ? event.getY() : -1;
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                && start[0] >= 0
                && event.getY() - start[0] > ui.dp(80)) {
              com.example.grocergo.data.RemoteActions.refresh();
              start[0] = -1;
            }
            return false;
          });
    }
    LinearLayout status = ui.card(get(app.screen(), R.id.hero));
    ui.title(status, "Chào " + data.driverProfile()[0]);
    android.widget.Switch online = new android.widget.Switch(app);
    online.setText(data.driverOnline() ? "Online · Đang nhận chuyến" : "Offline · Tạm ngừng nhận");
    online.setChecked(data.driverOnline());
    online.setMinHeight(ui.dp(48));
    status.addView(online);
    online.setOnCheckedChangeListener(
        (button, value) -> {
          data.setDriverOnline(value);
          if (!com.example.grocergo.data.RemoteActions.enabled()) app.refresh();
        });
    int count = 0, income = 0;
    String today =
        new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT)
            .format(new java.util.Date());
    for (Order order : orders.history())
      if (order.isDelivered()
          && orders.isCurrentDriver(order)
          && new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT)
              .format(new java.util.Date(order.deliveredAt))
              .equals(today)) {
        count++;
        income += order.currentQuote().delivery;
      }
    ui.body(status, money(income) + " · " + count + " chuyến hôm nay");
    LinearLayout items = get(app.screen(), R.id.items);
    boolean busy = orders.hasActiveTrip(), waiting = false;
    if (busy) ui.note(ui.card(items), "Hoàn tất chuyến đang giao trước khi nhận chuyến mới.");
    if (data.driverOnline())
      for (Order order : orders.history()) {
        if (!order.allReady()
            || order.isClaimed()
            || order.isDelivered()
            || !orders.isAvailableToDriver(order)) continue;
        waiting = true;
        tripCard(items, order, true, busy);
      }
    if (!waiting)
      ui.emptyState(
          items,
          R.drawable.ic_truck,
          data.driverOnline() ? "Chưa có chuyến mới" : "Bạn đang Offline",
          data.driverOnline()
              ? "Chuyến sẵn sàng sẽ xuất hiện tại đây."
              : "Bật Online để nhận chuyến mới. Chuyến hiện tại vẫn có thể hoàn tất.",
          "Làm mới",
          () -> {
            com.example.grocergo.data.RemoteActions.refresh();
            app.refresh();
          });
    for (Order order : orders.history())
      if (order.isClaimed() && !order.isDelivered() && orders.isCurrentDriver(order))
        tripCard(items, order, false, false);
    LinearLayout tools = get(app.screen(), R.id.tools);
    ui.heading(tools, "Quản lý tài xế", "", null);
    ui.link(
        tools,
        "Hồ sơ tài xế",
        "Ảnh đại diện, phương tiện và biển số",
        R.drawable.ic_user,
        () -> app.navigate(DRIVER_PROFILE));
    ui.link(
        tools,
        "Lịch sử chuyến",
        "Xem lại các chuyến đã hoàn tất",
        R.drawable.ic_clock,
        () -> {
          incomeMode = false;
          app.navigate(DRIVER_HISTORY);
        });
    ui.link(
        tools,
        "Thu nhập",
        "Tổng hợp tiền công từ chuyến đã giao",
        R.drawable.ic_card,
        () -> {
          incomeMode = true;
          app.navigate(DRIVER_HISTORY);
        });
    ui.logoutAction(app.actionFooter(), "Đăng xuất", app::logout);
  }

  private void tripCard(LinearLayout items, Order order, boolean waiting, boolean locked) {
    LinearLayout card = ui.card(items);
    ui.title(card, "Chuyến " + order.code());
    for (Stop stop : order.activeStops()) ui.note(card, "Lấy · " + stop.shop);
    ui.body(card, "→ " + order.address().street);
    Quote quote = order.currentQuote();
    ui.note(card, quote.route() + " · " + order.window());
    ui.note(card, "~" + quote.estimatedMinutes() + " phút · ước tính theo quãng đường");
    ui.price(card, "Tiền công", quote.delivery, false);
    ui.button(
            card,
            waiting ? (locked ? "Đang có chuyến" : "Nhận chuyến") : "Mở tuyến giao",
            () -> {
              if (waiting && !orders.claimTrip(order)) {
                app.refresh();
                return;
              }
              app.openOrder(order.number(), DRIVER_ROUTE);
            })
        .setEnabled(!locked);
  }

  public void showRoute(Order order) {
    Stage stage = order.stage();
    Quote quote = order.currentQuote();
    ui.hero(
        get(app.screen(), R.id.hero),
        "Chuyến " + order.code(),
        stage.title(),
        quote.route() + " · " + order.window(),
        R.drawable.ic_truck);
    LinearLayout tools = get(app.screen(), R.id.tools), items = get(app.screen(), R.id.items);
    if (stage == Stage.DELIVERING || stage == Stage.DELIVERED)
      ui.link(
          tools,
          "Bàn giao",
          order.address().street,
          R.drawable.ic_pin,
          () -> app.navigate(DRIVER_HANDOFF));
    ui.heading(
        items, "Điểm lấy hàng · " + order.pickedCount() + "/" + order.activeStopCount(), "", null);
    List<Stop> stops = order.stops();
    int displayIndex = 0;
    for (int i = 0; i < stops.size(); i++) {
      Stop stop = stops.get(i);
      if (stop.isCancelled()) continue;
      displayIndex++;
      LinearLayout card = ui.card(items);
      ui.title(card, "Điểm " + displayIndex + " · " + stop.shop);
      ui.badge(card, stop.statusLabel());
      if (stage == Stage.COLLECTING && i == order.nextPickup()) pickupChecklist(card, order, i);
      else for (int line : stop.lineIndexes()) ui.orderFood(card, order, line, stop.isReady());
    }
  }

  // chỉ cho xác nhận điểm lấy khi tài xế đã đối chiếu đủ từng món
  private void pickupChecklist(LinearLayout card, Order order, int index) {
    List<CheckBox> checks = new ArrayList<>();
    for (int lineIndex : order.stops().get(index).lineIndexes()) {
      Line line = order.line(lineIndex);
      ui.divider(card);
      ui.orderFood(card, order, lineIndex, true);
      CheckBox check = new CheckBox(card.getContext());
      String amount = line.describe(order.weighedGrams(lineIndex));
      check.setText("Đã đối chiếu · " + amount);
      check.setContentDescription("Đã đối chiếu " + line.product().name + " · " + amount);
      check.setMinHeight(ui.dp(48));
      card.addView(check);
      checks.add(check);
    }
    Button confirm =
        ui.button(
            card,
            "Xác nhận đã lấy đủ hàng",
            () -> {
              orders.pickupStop(order, index);
              if (order.stage() == Stage.DELIVERING) app.render(0);
              else app.refresh();
            });
    confirm.setEnabled(false);
    for (CheckBox check : checks)
      check.setOnCheckedChangeListener(
          (button, checked) -> {
            boolean complete = true;
            for (CheckBox entry : checks) complete &= entry.isChecked();
            confirm.setEnabled(complete);
          });
  }

  // bật xác nhận giao hàng sau khi đọc được ít nhất một ảnh bàn giao
  public void showHandoff(Order order) {
    ui.hero(
        get(app.screen(), R.id.hero),
        "Chuyến " + order.code(),
        order.isDelivered() ? "Đã giao hàng" : "Giao đến khách",
        order.window(),
        R.drawable.ic_truck);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, order.address().street);
    List<String> photos = order.handoverPhotos();
    if (order.isDelivered()) {
      OrderPhotos.showList(ui, card, photos, "Ảnh bàn giao");
      ui.badge(card, "Đã xác nhận bàn giao");
      return;
    }
    boolean hasPhoto = !photos.isEmpty();
    Button confirm =
        ui.button(
            app.actionFooter(),
            "Đã giao",
            () -> {
              orders.finishTrip(order);
              app.refresh();
            });
    confirm.setEnabled(false);
    OrderPhotos.showList(ui, card, photos, "Ảnh bàn giao", confirm::setEnabled);
    ui.note(
        card,
        hasPhoto
            ? "Đã chọn " + photos.size() + " ảnh bàn giao."
            : "Đính kèm ảnh bàn giao để hoàn tất chuyến.");
    if (!hasPhoto) {
      ui.button(card, "Chọn ảnh bàn giao", () -> app.chooseHandoverPhotos(true), true);
    } else {
      if (photos.size() < ImageCategory.HANDOVER.maxCount()) {
        ui.button(
            card,
            "Thêm ảnh bàn giao (" + photos.size() + "/" + ImageCategory.HANDOVER.maxCount() + ")",
            () -> app.chooseHandoverPhotos(false),
            true);
      }
      ui.button(card, "Đổi ảnh bàn giao", () -> app.chooseHandoverPhotos(true), true);
    }
  }

  public void showHistory() {
    LinearLayout tools = get(app.screen(), R.id.tools);
    ui.choices(
        tools,
        new String[] {"Lịch sử", "Thu nhập"},
        incomeMode ? 1 : 0,
        index -> {
          incomeMode = index == 1;
          app.refresh();
        });
    int count = 0, sum = 0;
    LinearLayout items = get(app.screen(), R.id.items);
    for (Order order : orders.history()) {
      if (!order.isDelivered() || !orders.isCurrentDriver(order)) continue;
      count++;
      sum += order.currentQuote().delivery;
      ui.link(
          items,
          "Chuyến " + order.code(),
          incomeMode
              ? money(order.currentQuote().delivery)
                  + " · "
                  + new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ROOT)
                      .format(new java.util.Date(order.deliveredAt))
              : order.address().name + " · Đã giao",
          R.drawable.ic_truck,
          () -> app.openOrder(order.number(), DRIVER_ROUTE));
    }
    ui.hero(
        get(app.screen(), R.id.hero),
        "Thu nhập từ chuyến đã giao",
        money(sum),
        count + " chuyến đã giao",
        R.drawable.ic_truck);
  }
}
