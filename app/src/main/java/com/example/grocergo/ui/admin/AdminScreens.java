package com.example.grocergo.ui.admin;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.data.AdminStore.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.service.ShippingCalculator.feeAtDistance;
import static com.example.grocergo.ui.common.MarketViews.Field;
import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.number;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import com.example.grocergo.ui.map.OsmMapPicker;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// hiển thị các màn vận hành mẫu dành cho quản trị viên
public final class AdminScreens {
  private static final int TK_NUM = InputType.TYPE_CLASS_NUMBER;
  private static final int TK_TEXT = InputType.TYPE_CLASS_TEXT;
  private static final int TK_DECIMAL = TK_NUM | InputType.TYPE_NUMBER_FLAG_DECIMAL;
  private final MainActivity app;
  private final MarketViews ui;
  private final DemoOrders orders;
  private final AdminStore state;
  private int partnerFilter;
  private int partnerStatusFilter;
  private int complaintFilter;
  private boolean allOrders, paidTab, reviewedTab, dirtyRules;
  private int editingArea = -2;

  public AdminScreens(MainActivity app, MarketViews ui, DemoStore data) {
    this.app = app;
    this.ui = ui;
    orders = data.orders();
    state = data.admin();
  }

  public void orders() {
    int active = 0, delivered = 0, awaiting = 0, revenue = 0;
    java.text.SimpleDateFormat dayFormat =
        new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
    String today = dayFormat.format(new java.util.Date());
    for (Order order : orders.history()) {
      if (!order.isDelivered() && order.stage() != Stage.CANCELLED) active++;
      if (order.isDelivered()
          && order.deliveredAt > 0
          && dayFormat.format(new java.util.Date(order.deliveredAt)).equals(today)) {
        delivered++;
        revenue += order.total();
      }
      if (!order.complaint.isEmpty() && order.complaintStatus == ComplaintStatus.PENDING)
        awaiting++;
    }
    LinearLayout hero = app.slot(R.id.hero);
    ui.note(
        hero,
        new java.text.SimpleDateFormat("EEEE, dd/MM", java.util.Locale.forLanguageTag("vi-VN"))
            .format(new java.util.Date()));
    LinearLayout row = ui.row(hero, 0);
    metric(row, "Đang xử lý", Integer.toString(active));
    metric(row, "Đã giao hôm nay", Integer.toString(delivered));
    row = ui.row(hero, 0);
    metric(row, "Khiếu nại chờ", Integer.toString(awaiting));
    metric(row, "Doanh thu hôm nay", money(revenue));
    LinearLayout tools = app.slot(R.id.tools);
    ui.heading(tools, "Công cụ quản trị", "", null);
    String[] names = {"Đối tác", "Khu vực", "Phí giao", "Cảnh báo", "Khiếu nại", "Đối soát"};
    com.example.grocergo.MainActivity.Page[] pages = {
      ADMIN_PARTNERS, ADMIN_AREAS, ADMIN_RULES, ADMIN_ALERTS, ADMIN_COMPLAINTS, ADMIN_PAYOUTS
    };
    int pending =
        (int) state.partners.stream().filter(p -> p.status == PartnerStatus.PENDING).count();
    int alerts = (int) state.alerts.stream().filter(x -> !x.reviewed).count();
    int[] badges = {pending, 0, 0, alerts, awaiting, 0};
    int[] icons = {
      R.drawable.ic_user,
      R.drawable.ic_pin,
      R.drawable.ic_truck,
      R.drawable.ic_bell,
      R.drawable.ic_chat,
      R.drawable.ic_card
    };
    String[] descriptions = {
      "Duyệt và quản lý hồ sơ",
      "Vùng giao và khung giờ",
      "Phí giao và phân đơn",
      "Giá và bằng chứng ảnh cân",
      "Đối chiếu yêu cầu của khách",
      "Chi trả tiền hàng cho sạp"
    };
    LinearLayout toolsList = new LinearLayout(app);
    toolsList.setOrientation(LinearLayout.VERTICAL);
    toolsList.setBackgroundResource(R.drawable.bg_card);
    toolsList.setClipToOutline(true);
    ui.append(tools, toolsList, 6);
    for (int i = 0; i < names.length; i++) {
      final int index = i;
      ui.listLink(
          toolsList,
          names[i] + (badges[i] > 0 ? " (" + badges[i] + ")" : ""),
          descriptions[i],
          icons[i],
          () -> app.navigate(pages[index]));
    }
    LinearLayout items = app.slot(R.id.items);
    ui.heading(
        items,
        "Đơn gần đây",
        allOrders ? "Thu gọn" : "Xem tất cả",
        () -> {
          allOrders = !allOrders;
          app.refresh();
        });
    int count = 0;
    for (Order order : orders.history()) {
      if (!allOrders && count++ >= 3) break;
      LinearLayout card = ui.card(items);
      card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
      ui.heading(card, order.code(), money(order.total()), null);
      ui.note(card, order.address.name + " · " + order.window());
      ui.badge(card, order.stage().label);
      card.setOnClickListener(v -> inspectOrder(order));
      card.setFocusable(true);
    }
    if (orders.history().isEmpty())
      ui.emptyState(
          items,
          R.drawable.ic_order,
          "Chưa có đơn hàng",
          "Đơn mới sẽ hiển thị tại đây.",
          "Làm mới",
          () -> {
            com.example.grocergo.data.RemoteActions.refresh();
            app.refresh();
          });
    ui.logoutAction(app.actionFooter(), "Đăng xuất quản trị", app::logout);
  }

  private void metric(LinearLayout row, String label, String value) {
    LinearLayout card = ui.card(row);
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    lp.setMargins(ui.dp(4), ui.dp(3), ui.dp(4), ui.dp(3));
    card.setLayoutParams(lp);
    card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
    card.setMinimumHeight(ui.dp(68));
    ui.note(card, label);
    android.widget.TextView amount = ui.body(card, value);
    amount.setTextSize(20);
    amount.setTypeface(null, android.graphics.Typeface.BOLD);
    amount.setTextColor(ui.color(R.color.forest));
  }

  private void inspectOrder(Order order) {
    LinearLayout content = (LinearLayout) ui.inflate(R.layout.view_stack, null);
    content.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(20));
    ui.title(content, order.code());
    ui.badge(content, order.stage().label);
    ui.divider(content);
    ui.title(content, "Giao nhận");
    ui.body(content, order.address.street);
    ui.note(content, order.window());
    ui.divider(content);
    ui.title(content, "Tài xế");
    ui.body(content, order.dispatchDriver.isEmpty() ? "Chưa gán" : order.dispatchDriver);
    ui.note(content, order.currentQuote().route());
    ui.divider(content);
    ui.title(content, "Điểm lấy hàng");
    for (Stop stop : order.stops) ui.body(content, stop.shop + " · " + stop.state.label);
    android.widget.ScrollView scroll = new android.widget.ScrollView(app);
    scroll.addView(content);
    AlertDialog.Builder overview =
        new AlertDialog.Builder(app)
            .setTitle("Chi tiết đơn giao hàng")
            .setView(scroll)
            .setNegativeButton("Đóng", null);
    List<Partner> drivers = state.approvedDrivers();
    if (order.isOverdue(System.currentTimeMillis())) {
      overview.setPositiveButton(
          "Hủy đơn quá giờ", (dialog, button) -> confirmOverdueCancellation(order));
    } else if (!drivers.isEmpty()
        && !order.claimed
        && order.stage() != Stage.CANCELLED
        && !order.isDelivered()) {
      String[] labels =
          drivers.stream()
              .map(partner -> partner.name + " · " + partner.detail)
              .toArray(String[]::new);
      overview.setPositiveButton(
          "Gán tài xế",
          (dialog, button) ->
              ui.pick(
                  "Tài xế đã duyệt",
                  labels,
                  drivers.indexOf(state.partner(order.dispatchDriverId)),
                  index -> {
                    Partner selected = drivers.get(index);
                    if (com.example.grocergo.data.RemoteActions.enabled()) {
                      com.example.grocergo.data.RemoteActions.send(
                          "assignDriver", order.number(), selected.id);
                      return;
                    }
                    order.dispatchDriver = selected.name;
                    order.dispatchDriverId = selected.id;
                    app.changed();
                  }));
    }
    overview.show();
  }

  private void confirmOverdueCancellation(Order order) {
    new AlertDialog.Builder(app)
        .setTitle("Hủy đơn " + order.code() + "?")
        .setMessage(
            "Đơn đã quá khung giờ giao. Ví khách sẽ nhận lại " + money(order.hold()) + " tạm giữ.")
        .setNegativeButton("Giữ đơn", null)
        .setPositiveButton(
            "Hủy và hoàn tiền",
            (dialog, button) -> {
              orders.cancelOverdue(order, System.currentTimeMillis());
              app.refresh();
            })
        .show();
  }

  public static List<Partner> filterPartners(
      List<Partner> partners, int typeFilter, int statusFilter) {
    List<Partner> result = new ArrayList<>();
    for (Partner partner : partners) {
      if (typeFilter != 0 && (typeFilter == 2) != partner.driver) continue;
      if (statusFilter == 1 && partner.status != PartnerStatus.PENDING) continue;
      if (statusFilter == 2 && partner.status != PartnerStatus.APPROVED) continue;
      if (statusFilter == 3 && partner.status != PartnerStatus.REJECTED) continue;
      result.add(partner);
    }
    return result;
  }

  // xem và duyệt hồ sơ đăng ký của người bán hoặc tài xế
  public void partners() {
    ui.hero(
        app.slot(R.id.hero),
        "Hồ sơ mẫu",
        "Duyệt đối tác",
        "Xác nhận gian hàng và tài xế trước khi vận hành.",
        R.drawable.ic_user);
    LinearLayout tools = app.slot(R.id.tools);
    ui.choices(
        tools,
        new String[] {"Tất cả", "Gian hàng", "Tài xế"},
        partnerFilter,
        index -> {
          partnerFilter = index;
          app.refresh();
        });
    List<Partner> byType = filterPartners(state.partners, partnerFilter, 0);
    int pendingCount = 0, approvedCount = 0, rejectedCount = 0;
    for (Partner p : byType) {
      if (p.status == PartnerStatus.PENDING) pendingCount++;
      else if (p.status == PartnerStatus.APPROVED) approvedCount++;
      else if (p.status == PartnerStatus.REJECTED) rejectedCount++;
    }
    ui.choices(
        tools,
        new String[] {
          "Tất cả (" + byType.size() + ")",
          "Chờ duyệt (" + pendingCount + ")",
          "Đã duyệt (" + approvedCount + ")",
          "Đã từ chối (" + rejectedCount + ")"
        },
        partnerStatusFilter,
        index -> {
          partnerStatusFilter = index;
          app.refresh();
        });
    LinearLayout items = app.slot(R.id.items);
    List<Partner> visible = filterPartners(state.partners, partnerFilter, partnerStatusFilter);
    for (Partner partner : visible) {
      ui.link(
          items,
          partner.name,
          partner.status.label + " · " + partner.detail,
          partner.driver ? R.drawable.ic_truck : R.drawable.ic_shop,
          () -> inspectPartner(partner));
    }
    if (visible.isEmpty()) {
      String emptyMsg =
          partnerStatusFilter == 1
              ? "Không có hồ sơ chờ duyệt."
              : partnerStatusFilter == 2
                  ? "Chưa có hồ sơ nào được duyệt."
                  : partnerStatusFilter == 3
                      ? "Không có hồ sơ bị từ chối."
                      : "Chưa có hồ sơ đối tác nào.";
      ui.note(ui.card(items), emptyMsg);
    }
  }

  private void inspectPartner(Partner partner) {
    AlertDialog.Builder detail =
        new AlertDialog.Builder(app)
            .setTitle(partner.name)
            .setMessage(partner.detail + "\n" + partner.status.label)
            .setNegativeButton("Đóng", null);
    if (partner.status == PartnerStatus.PENDING) {
      detail.setPositiveButton(
          "Duyệt", (dialog, button) -> decidePartner(partner, PartnerStatus.APPROVED));
      detail.setNeutralButton(
          "Từ chối", (dialog, button) -> decidePartner(partner, PartnerStatus.REJECTED));
    }
    detail.show();
  }

  private void decidePartner(Partner partner, PartnerStatus status) {
    partner.status = status;
    state.save();
    app.refresh();
  }

  public void areas() {

    LinearLayout tools = app.slot(R.id.tools);
    if (editingArea == -2)
      ui.button(
          tools,
          "Thêm khu vực",
          () -> {
            editingArea = -1;
            app.render(0);
          });
    else areaForm(tools);
    LinearLayout items = app.slot(R.id.items);
    for (int i = 0; i < state.areas.size(); i++) {
      final int index = i;
      Area area = state.areas.get(i);
      String status =
          area.center == null ? "Cần ghim tâm khu vực" : area.active ? "Đang mở" : "Đã đóng";
      ui.link(
          items,
          area.name,
          status
              + " · Tươi "
              + area.freshRadius
              + " km · Khô "
              + area.dryRadius
              + " km · "
              + area.start
              + " – "
              + area.end,
          R.drawable.ic_pin,
          () -> {
            editingArea = index;
            app.render(0);
          });
    }
  }

  private void areaForm(LinearLayout tools) {
    Area area =
        editingArea >= 0
            ? state.areas.get(editingArea)
            : new Area("", 4, 8, "07:30", "08:30", "09:30", true, null);
    LinearLayout card = ui.card(tools);
    ui.title(card, editingArea >= 0 ? "Sửa khu vực" : "Thêm khu vực");
    ui.body(card, "Vị trí");
    Field name = ui.field(card, "Tên khu vực", area.name, TK_TEXT, 55, false);
    GeoPoint[] center = {area.center};
    Button map =
        ui.button(
            card,
            center[0] == null ? "Ghim tâm khu vực" : "Đã ghim tâm · Đổi vị trí",
            () -> {},
            true);
    ui.title(card, "Bán kính phục vụ");
    Field fresh = ui.field(card, "Bán kính đồ tươi (km)", "" + area.freshRadius, TK_NUM, 3, false);
    Field dry = ui.field(card, "Bán kính đồ khô (km)", "" + area.dryRadius, TK_NUM, 3, false);
    ui.title(card, "Khung giờ");
    Field cutoff = timeField(card, "Giờ chốt", area.cutoff);
    LinearLayout times = ui.row(card, 0);
    LinearLayout from = new LinearLayout(app), to = new LinearLayout(app);
    from.setOrientation(LinearLayout.VERTICAL);
    to.setOrientation(LinearLayout.VERTICAL);
    times.addView(from, new LinearLayout.LayoutParams(0, -2, 1));
    times.addView(to, new LinearLayout.LayoutParams(0, -2, 1));
    Field start = timeField(from, "Giao từ", area.start);
    Field end = timeField(to, "Giao đến", area.end);
    ui.note(card, "Giờ chốt phải sớm hơn giờ bắt đầu giao.");
    boolean[] active = {area.active};
    android.widget.Switch toggle = new android.widget.Switch(app);
    toggle.setText("Đang hoạt động");
    toggle.setChecked(active[0]);
    toggle.setMinHeight(ui.dp(48));
    card.addView(toggle);
    toggle.setOnCheckedChangeListener((v, value) -> active[0] = value);
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu khu vực",
            () -> {
              Area entry =
                  new Area(
                      name.value(),
                      number(fresh.value()),
                      number(dry.value()),
                      cutoff.value(),
                      start.value(),
                      end.value(),
                      active[0],
                      center[0]);
              if (editingArea < 0) state.areas.add(entry);
              else state.areas.set(editingArea, entry);
              editingArea = -2;
              state.save();
              app.render(0);
            });
    Runnable validate =
        () -> {
          boolean radii =
              number(fresh.value()) > 0
                  && number(fresh.value()) <= 100
                  && number(dry.value()) > 0
                  && number(dry.value()) <= 100;
          boolean hours =
              time(cutoff.value())
                  && time(start.value())
                  && time(end.value())
                  && cutoff.value().compareTo(start.value()) < 0
                  && start.value().compareTo(end.value()) < 0;
          save.setEnabled(!name.value().isEmpty() && center[0] != null && radii && hours);
          name.helper(
              name.value().isEmpty() ? "Nhập tên khu vực" : "",
              name.value().isEmpty(),
              ui.color(R.color.muted));
          fresh.helper(
              radii ? "" : "Bán kính phải từ 1 đến 100 km", !radii, ui.color(R.color.muted));
          end.helper(hours ? "" : "Giờ chốt < giao từ < giao đến", !hours, ui.color(R.color.muted));
        };
    map.setOnClickListener(
        v ->
            OsmMapPicker.show(
                ui,
                card,
                center[0],
                number(fresh.value()),
                number(dry.value()),
                point -> {
                  center[0] = point;
                  map.setText("Đã ghim tâm · Đổi vị trí");
                  validate.run();
                  com.example.grocergo.ui.map.AddressLookup.reverse(
                      app,
                      point,
                      label -> {
                        if (map.isAttachedToWindow() && center[0] == point && !label.isEmpty())
                          map.setText(label);
                      });
                }));
    watch(validate, name, fresh, dry, cutoff, start, end);
    ui.button(
        card,
        "Hủy",
        () -> {
          editingArea = -2;
          app.render(0);
        },
        true);
  }

  private Field timeField(LinearLayout card, String label, String value) {
    Field field = ui.field(card, label, value, TK_TEXT, 5, false);
    field.entry.setFocusable(false);
    field.entry.setOnClickListener(
        v -> {
          String[] pieces = field.value().split(":");
          int hour = number(pieces[0]), minute = pieces.length > 1 ? number(pieces[1]) : 0;
          new android.app.TimePickerDialog(
                  app,
                  (view, h, m) ->
                      field.entry.setText(String.format(java.util.Locale.ROOT, "%02d:%02d", h, m)),
                  hour,
                  minute,
                  true)
              .show();
        });
    return field;
  }

  // chỉnh tham số phí giao và xem ví dụ tiền phí trước khi lưu
  public boolean confirmDiscard(Runnable leave) {
    if (!dirtyRules) return false;
    new AlertDialog.Builder(app)
        .setTitle("Bỏ thay đổi chưa lưu?")
        .setNegativeButton("Tiếp tục sửa", null)
        .setPositiveButton(
            "Bỏ thay đổi",
            (d, w) -> {
              dirtyRules = false;
              leave.run();
            })
        .show();
    return true;
  }

  public void rules() {
    LinearLayout items = app.slot(R.id.items);
    LinearLayout card = ui.card(items);
    ui.title(card, "Phí giao hàng");
    FeePolicy fees = state.fees;
    Field base = integer(card, "Phí cơ bản (đ)", fees.base, 9);
    Field included = decimal(card, "Km có trong phí cơ bản", fees.includedTenths);
    Field perKm = integer(card, "Phí mỗi km vượt (đ)", fees.perKm, 9);
    Field perStop = integer(card, "Phí mỗi điểm lấy thêm (đ)", fees.perStop, 9);
    card = ui.card(items);
    ui.title(card, "Hoa hồng");
    Field commission = integer(card, "Hoa hồng gian hàng (%)", fees.commissionPercent, 3);
    card = ui.card(items);
    ui.title(card, "Phân đơn");
    Field gap = decimal(card, "Khoảng cách tối đa giữa điểm lấy (km)", state.maxGapTenths);
    Field rotation = integer(card, "Tỷ lệ xoay vòng sạp mới (%)", state.rotationPercent, 3);
    card = ui.card(items);
    ui.title(card, "Tính thử");
    Field distance = decimal(card, "Quãng đường (km)", 29);
    Field stops = integer(card, "Số điểm lấy", 2, 1);
    android.widget.TextView example = ui.body(card, "");
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu thay đổi",
            () ->
                new AlertDialog.Builder(app)
                    .setTitle("Lưu quy tắc mới?")
                    .setMessage(
                        "Áp dụng cho giỏ hàng và đơn đặt sau khi lưu. Đơn đã đặt giữ nguyên phí.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton(
                        "Lưu",
                        (d, w) -> {
                          state.fees = feesFrom(base, included, perKm, perStop, commission);
                          state.maxGapTenths = tenths(gap.value());
                          state.rotationPercent = number(rotation.value());
                          dirtyRules = false;
                          state.save();
                          app.refresh();
                        })
                    .show());
    String initial =
        base.value()
            + included.value()
            + perKm.value()
            + perStop.value()
            + commission.value()
            + gap.value()
            + rotation.value();
    Runnable validate =
        () -> {
          FeePolicy candidate = feesFrom(base, included, perKm, perStop, commission);
          boolean valid =
              candidate != null
                  && tenths(gap.value()) >= 1
                  && tenths(gap.value()) <= 200
                  && rotation.value().matches("[0-9]{1,3}")
                  && number(rotation.value()) <= 100;
          dirtyRules =
              !initial.equals(
                  base.value()
                      + included.value()
                      + perKm.value()
                      + perStop.value()
                      + commission.value()
                      + gap.value()
                      + rotation.value());
          save.setEnabled(valid && dirtyRules);
          int km = tenths(distance.value()), points = number(stops.value());
          if (valid && km >= 0 && km <= 10000 && points >= 1 && points <= 3) {
            int extra = Math.max(0, km - candidate.includedTenths),
                over = (int) ((extra * (long) candidate.perKm + 5) / 10),
                pick = (points - 1) * candidate.perStop;
            example.setText(
                money(candidate.base)
                    + " + "
                    + money(over)
                    + " + "
                    + money(pick)
                    + " = "
                    + money(feeAtDistance(km, points, candidate)));
          } else example.setText("Nhập phí hợp lệ, quãng đường và 1–3 điểm lấy.");
        };
    watch(validate, base, included, perKm, perStop, commission, gap, rotation, distance, stops);
  }

  private FeePolicy feesFrom(
      Field base, Field included, Field perKm, Field perStop, Field commission) {
    int km = tenths(included.value());
    int percent = number(commission.value());
    if (km < 0
        || km > 300
        || !base.value().matches("[0-9.]+")
        || !perKm.value().matches("[0-9.]+")
        || !perStop.value().matches("[0-9.]+")
        || !commission.value().matches("[0-9]{1,3}")
        || percent > 100
        || number(base.value()) > 1000000
        || number(perKm.value()) > 1000000
        || number(perStop.value()) > 1000000) return null;
    return new FeePolicy(
        number(base.value()), km, number(perKm.value()), number(perStop.value()), percent);
  }

  public void alerts() {
    LinearLayout tools = app.slot(R.id.tools);
    ui.button(tools, "Cài đặt ngưỡng ⚙", this::alertSettings, true);
    int needed =
        (int)
            state.alerts.stream()
                .filter(
                    x ->
                        !x.reviewed
                            && (x.variance < 0
                                || x.variance >= (state.highVariance ? 25 : state.normalThreshold)))
                .count();
    ui.choices(
        tools,
        new String[] {"Cần xem (" + needed + ")", "Đã xem"},
        reviewedTab ? 1 : 0,
        index -> {
          reviewedTab = index == 1;
          app.refresh();
        });
    LinearLayout items = app.slot(R.id.items);
    int threshold = state.highVariance ? 25 : state.normalThreshold;
    for (Alert alert : state.alerts) {
      if (alert.reviewed != reviewedTab
          || !reviewedTab && alert.variance >= 0 && alert.variance < threshold) continue;
      LinearLayout card = ui.card(items);
      android.graphics.drawable.GradientDrawable border =
          new android.graphics.drawable.GradientDrawable();
      border.setColor(android.graphics.Color.WHITE);
      border.setCornerRadius(ui.dp(20));
      int severity =
          alert.reviewed
              ? 0xff7a8b80
              : alert.variance < 0 || alert.variance >= 25 ? 0xffb3261e : 0xffb85c1a;
      border.setStroke(ui.dp(1), severity);
      card.setBackground(border);
      ui.heading(
          card,
          alert.variance < 0 ? "⚠ Trùng ảnh cân" : "↑ " + alert.title,
          alert.variance < 0 ? "Cần đối chiếu" : "Giá",
          null);
      ui.body(card, alert.shop);
      ui.note(
          card,
          alert.variance < 0
              ? alert.detail
              : "Lệch " + alert.variance + "% · ngưỡng " + threshold + "%");
      ui.note(
          card,
          alert.createdAt > 0
              ? new java.text.SimpleDateFormat("HH:mm · dd/MM", java.util.Locale.ROOT)
                  .format(new java.util.Date(alert.createdAt))
              : "Chưa lưu thời điểm phát hiện");
      card.setOnClickListener(v -> inspectAlert(alert));
      card.setFocusable(true);
    }
    if (items.getChildCount() == 0)
      ui.emptyState(
          items,
          R.drawable.ic_check,
          "Không có cảnh báo",
          "Các cảnh báo phù hợp sẽ xuất hiện tại đây.",
          "Làm mới",
          app::refresh);
  }

  private void alertSettings() {
    LinearLayout form = (LinearLayout) ui.inflate(R.layout.view_stack, null);
    form.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(16));
    Field normal = integer(form, "Ngưỡng thường (%)", state.normalThreshold, 3);
    android.widget.Switch season = new android.widget.Switch(app);
    season.setText("Mùa biến động · ngưỡng 25%");
    season.setChecked(state.highVariance);
    season.setMinHeight(ui.dp(48));
    form.addView(season);
    android.app.Dialog dialog = ui.showBottomSheet(form, "Cài đặt cảnh báo");
    Button save =
        ui.button(
            form,
            "Lưu ngưỡng",
            () -> {
              state.normalThreshold = number(normal.value());
              state.highThreshold = 25;
              state.highVariance = season.isChecked();
              state.save();
              dialog.dismiss();
              app.refresh();
            });
    watch(
        () -> {
          boolean valid = normal.value().matches("[0-9]{1,3}") && number(normal.value()) <= 100;
          save.setEnabled(valid);
          normal.helper(valid ? "" : "Nhập từ 0 đến 100", !valid, ui.color(R.color.muted));
        },
        normal);
  }

  private void inspectAlert(Alert alert) {
    LinearLayout form = (LinearLayout) ui.inflate(R.layout.view_stack, null);
    form.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(16));
    ui.title(form, alert.shop);
    ui.body(form, alert.detail.replace("Dữ liệu mẫu có", "Phát hiện"));
    ui.note(
        form,
        alert.evidence.isEmpty()
            ? "Chưa có bằng chứng đính kèm. Cần xác minh trước khi kết luận."
            : alert.evidence);
    if (!alert.photos.isEmpty()) {
      LinearLayout comparison = new LinearLayout(app);
      comparison.setOrientation(LinearLayout.HORIZONTAL);
      form.addView(comparison);
      for (int i = 0; i < Math.min(2, alert.photos.size()); i++) {
        LinearLayout column = new LinearLayout(app);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        params.setMargins(ui.dp(4), 0, ui.dp(4), 0);
        comparison.addView(column, params);
        ui.note(column, "Ảnh " + (i + 1));
        OrderPhotos.show(ui, column, alert.photos.get(i), "Bằng chứng " + (i + 1));
      }
    }
    Field note = ui.field(form, "Ghi chú xử lý", alert.reviewNote, TK_TEXT, 500, true);
    android.widget.ScrollView scroll = new android.widget.ScrollView(app);
    scroll.addView(form);
    AlertDialog.Builder detail =
        new AlertDialog.Builder(app)
            .setTitle(alert.title)
            .setView(scroll)
            .setNegativeButton("Đóng", null);
    if (!alert.reviewed)
      detail.setPositiveButton(
          "Đánh dấu đã xem",
          (d, w) -> {
            alert.reviewed = true;
            alert.reviewNote = note.value();
            alert.reviewedAt = System.currentTimeMillis();
            state.save();
            app.refresh();
          });
    detail.show();
  }

  public static List<Order> filterComplaints(List<Order> history, int statusFilter) {
    List<Order> result = new ArrayList<>();
    for (Order order : history) {
      if (order.complaint.isEmpty()) continue;
      boolean isPending = order.complaintStatus == ComplaintStatus.PENDING;
      if (statusFilter == 0 && !isPending) continue;
      if (statusFilter == 1 && isPending) continue;
      result.add(order);
    }
    return result;
  }

  // đối chiếu bằng chứng của khách, sạp và tài xế trước khi duyệt hoàn
  public void complaints() {
    ui.hero(
        app.slot(R.id.hero),
        "Đơn trên điện thoại",
        "Khiếu nại và hoàn tiền",
        "Đối chiếu ảnh và hoàn toàn bộ giá trị món bị lỗi.",
        R.drawable.ic_chat);
    List<Order> allComplaints = filterComplaints(orders.history(), 2);
    int pendingCount = 0, resolvedCount = 0;
    for (Order order : allComplaints) {
      if (order.complaintStatus == ComplaintStatus.PENDING) pendingCount++;
      else resolvedCount++;
    }
    ui.choices(
        app.slot(R.id.tools),
        new String[] {
          "Chưa xử lý (" + pendingCount + ")",
          "Đã xử lý (" + resolvedCount + ")",
          "Tất cả (" + allComplaints.size() + ")"
        },
        complaintFilter,
        index -> {
          complaintFilter = index;
          app.refresh();
        });
    LinearLayout items = app.slot(R.id.items);
    List<Order> visible = filterComplaints(orders.history(), complaintFilter);
    for (Order order : visible) {
      LinearLayout card = ui.card(items);
      ui.title(card, order.code());
      String customer = order.customerPhone.isEmpty() ? "Khách hàng" : order.customerPhone;
      String shopInfo =
          order.complaintLine >= 0 && order.complaintLine < order.lineCount()
              ? " · Sạp: " + order.assignedShop(order.complaintLine)
              : "";
      String timeInfo =
          order.deliveredAt > 0
              ? " · Giao lúc "
                  + new java.text.SimpleDateFormat("HH:mm dd/MM", java.util.Locale.ROOT)
                      .format(new java.util.Date(order.deliveredAt))
              : "";
      ui.body(card, "Khách: " + customer + shopInfo + timeInfo);
      ui.note(card, order.complaint);
      String statusLabel =
          order.complaintStatus == ComplaintStatus.PENDING
              ? "Chưa xử lý"
              : order.complaintStatus == ComplaintStatus.APPROVED ? "Đã duyệt" : "Đã từ chối";
      ui.badge(card, statusLabel);
      complaintEvidence(card, order);
      if (order.refundAmount > 0)
        ui.price(card, "Đã hoàn vào ví khách", order.refundAmount, true);
      if (order.complaintStatus == ComplaintStatus.PENDING) {
        if (order.complaintLine >= 0 && order.complaintLine < order.lineCount()) {
          ui.price(card, "Hoàn 100% tiền món", order.actual(order.complaintLine), true);
          ui.button(card, "Duyệt hoàn tiền", () -> confirmRefund(order, order.complaintLine));
        } else ui.button(card, "Chọn món cần hoàn", () -> chooseRefundLine(order));
        ui.button(
            card,
            "Từ chối yêu cầu",
            () -> {
              orders.resolveComplaint(order, -1, false);
              app.refresh();
            },
            true);
      }
    }
    if (visible.isEmpty()) {
      String emptyMsg =
          complaintFilter == 0
              ? "Không có khiếu nại chưa xử lý."
              : complaintFilter == 1
                  ? "Chưa có khiếu nại nào được xử lý."
                  : "Chưa có khiếu nại nào.";
      ui.note(ui.card(items), emptyMsg);
    }
  }

  private void complaintEvidence(LinearLayout card, Order order) {
    if (order.complaintLine >= 0 && order.complaintLine < order.lineCount()) {
      ui.body(
          card,
          order.line(order.complaintLine).product().name
              + " · "
              + order.assignedShop(order.complaintLine));
    }
    evidencePhotos(
        card,
        "Ảnh của khách",
        order.complaintPhotos(),
        order.hasComplaintPhoto() ? "Có ảnh mẫu." : "Chưa có ảnh của khách.");
    for (int i = 0; i < order.lineCount(); i++) {
      if (order.isCancelledLine(i) || (order.complaintLine >= 0 && order.complaintLine != i))
        continue;
      String title = "Ảnh cân · " + order.line(i).product().name;
      String note =
          order.line(i).fixedWeight()
              ? "Món bán theo số lượng."
              : order.hasScalePhoto(i) ? "Có ảnh cân mẫu." : "Chưa có ảnh cân.";
      evidencePhotos(card, title, order.scalePhotos(i), note);
    }
    evidencePhotos(card, "Ảnh bàn giao", order.handoverPhotos(), "Chưa có ảnh bàn giao.");
  }

  private void evidencePhotos(
      LinearLayout card, String title, List<String> sources, String emptyMessage) {
    ui.title(card, title);
    if (sources == null || sources.isEmpty()) ui.note(card, emptyMessage);
    else OrderPhotos.showList(ui, card, sources, title);
  }

  private void chooseRefundLine(Order order) {
    List<Integer> indexes = new ArrayList<>();
    List<String> labels = new ArrayList<>();
    for (int i = 0; i < order.lineCount(); i++)
      if (!order.isCancelledLine(i)) {
        indexes.add(i);
        labels.add(order.line(i).product().name + " · " + money(order.actual(i)));
      }
    if (!labels.isEmpty())
      ui.pick(
          "Chọn món cần hoàn",
          labels.toArray(new String[0]),
          -1,
          index -> confirmRefund(order, indexes.get(index)));
  }

  private void confirmRefund(Order order, int line) {
    new AlertDialog.Builder(app)
        .setTitle(order.line(line).product().name)
        .setMessage(
            "Hoàn "
                + money(order.actual(line))
                + " vào ví khách và khấu trừ vào số dư sạp "
                + order.assignedShop(line)
                + ".")
        .setNegativeButton("Hủy", null)
        .setPositiveButton(
            "Xác nhận hoàn",
            (dialog, button) -> {
              orders.resolveComplaint(order, line, true);
              app.refresh();
            })
        .show();
  }

  // hiển thị số dư chờ chi sau hoa hồng và các khoản hoàn
  public void payouts() {
    Map<String, DemoOrders.Payout> byShop = orders.payouts();
    LinearLayout hero = app.slot(R.id.hero);
    int total = 0, count = 0;
    for (DemoOrders.Payout p : byShop.values())
      if (p.pendingCount() > 0) {
        total += p.balance();
        count++;
      }
    LinearLayout summary = ui.card(hero);
    ui.price(summary, "Tổng chờ chi", total, true);
    ui.note(
        summary,
        count
            + " sạp · đến "
            + new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ROOT)
                .format(new java.util.Date()));
    ui.choices(
        hero,
        new String[] {"Chờ chi (" + count + ")", "Đã chi"},
        paidTab ? 1 : 0,
        index -> {
          paidTab = index == 1;
          app.refresh();
        });
    LinearLayout items = app.slot(R.id.items);
    if (paidTab) {
      for (DemoOrders.PayoutReceipt receipt : orders.payoutHistory()) {
        LinearLayout card = ui.card(items);
        ui.title(card, receipt.shop);
        ui.price(card, "Đã chi", receipt.amount, true);
        ui.note(
            card,
            receipt.reference
                + " · "
                + new java.text.SimpleDateFormat("HH:mm dd/MM/yyyy", java.util.Locale.ROOT)
                    .format(new java.util.Date(receipt.time)));
      }
    } else
      for (Map.Entry<String, DemoOrders.Payout> entry : byShop.entrySet()) {
        String shop = entry.getKey();
        DemoOrders.Payout p = entry.getValue();
        if (p.pendingCount() == 0 && p.refund() == 0) continue;
        LinearLayout card = ui.card(items);
        ui.title(card, shop);
        ui.note(card, p.pendingCount() + " đơn chờ chi");
        ui.price(card, "Tiền hàng", p.gross(), false);
        ui.price(card, "Hoa hồng theo tỷ lệ từng đơn", -p.fee(), false);
        ui.price(card, "Khấu trừ hoàn", -p.refund(), false);
        ui.price(card, "Số dư chờ chi", p.balance(), true);
        ui.button(
            card,
            "Xem đơn và tỷ lệ",
            () -> {
              LinearLayout list = (LinearLayout) ui.inflate(R.layout.view_stack, null);
              list.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(16));
              for (Order order : orders.history())
                if (order.isDelivered() && !order.paidShops.contains(shop))
                  for (Stop stop : order.stops())
                    if (!stop.isCancelled() && stop.shop.equals(shop)) {
                      ui.body(
                          list, order.code() + " · hoa hồng " + order.fees.commissionPercent + "%");
                      ui.note(list, order.window());
                    }
              android.widget.ScrollView scroll = new android.widget.ScrollView(app);
              scroll.addView(list);
              new AlertDialog.Builder(app)
                  .setTitle(shop)
                  .setView(scroll)
                  .setPositiveButton("Đóng", null)
                  .show();
            },
            true);
        if (p.canPay())
          ui.button(
              card,
              "Xác nhận đã chi",
              () ->
                  new AlertDialog.Builder(app)
                      .setTitle(shop)
                      .setMessage("Xác nhận đã chi " + money(p.balance()) + "?")
                      .setNegativeButton("Hủy", null)
                      .setPositiveButton(
                          "Xác nhận",
                          (d, w) -> {
                            orders.recordPayout(shop);
                            app.refresh();
                          })
                      .show());
      }
    if (items.getChildCount() == 0)
      ui.note(ui.card(items), paidTab ? "Chưa có lịch sử chi trả." : "Không có sạp chờ chi.");
  }

  private Field integer(LinearLayout target, String label, int value, int limit) {
    return ui.field(
        target,
        label,
        label.contains("(đ)") ? money(value).replace("đ", "") : Integer.toString(value),
        TK_NUM,
        limit,
        false);
  }

  private Field decimal(LinearLayout target, String label, int value) {
    return ui.field(target, label, value / 10 + "." + value % 10, TK_DECIMAL, 5, false);
  }

  private void watch(Runnable validate, Field... fields) {
    for (Field field : fields) ui.watch(field.entry, value -> validate.run());
    validate.run();
  }

  private static int tenths(String value) {
    try {
      return new BigDecimal(value.replace(',', '.')).movePointRight(1).intValueExact();
    } catch (IllegalArgumentException | ArithmeticException error) {
      return -1;
    }
  }

  private static boolean time(String value) {
    return value.matches("(?:[01]\\d|2[0-3]):[0-5]\\d");
  }
}
