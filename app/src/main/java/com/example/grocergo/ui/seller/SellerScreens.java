package com.example.grocergo.ui.seller;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.model.MarketData.StopState.ACCEPTED;
import static com.example.grocergo.ui.common.MarketViews.*;
import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.number;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntSupplier;

// dựng các màn xử lý đơn, tồn kho và đối soát của gian hàng
public final class SellerScreens {
  private final MarketViews ui;
  private final DemoStore data;
  private final DemoOrders orders;
  private final MainActivity app;
  private final String[] departments = Listing.departments();
  private final String[] standardUnits = Listing.units();
  private int editingListing = -1, saleOffset, catalogFilter;
  private String inventoryQuery = "";
  private String[] profileDraft;

  public String[] profileDraft() {
    return profileDraft;
  }

  public void restoreProfileDraft(String[] values) {
    profileDraft = values;
  }

  public void setProfilePhoto(ImageCategory category, String source) {
    if (profileDraft == null) profileDraft = data.sellerFullProfile();
    profileDraft[category == ImageCategory.COVER ? 8 : 7] = source;
  }

  public SellerScreens(MarketViews ui, DemoStore data, MainActivity app) {
    this.ui = ui;
    this.data = data;
    orders = data.orders();
    this.app = app;
  }

  public int editingListing() {
    return editingListing;
  }

  public void setEditingListing(int id) {
    editingListing = id;
  }

  public void showOrders() {
    String shop = data.accounts().partnerName();
    ui.hero(
        get(app.screen(), R.id.hero),
        "Gian hàng",
        shop,
        "Chuẩn bị các món được phân cho sạp.",
        R.drawable.ic_shop);
    LinearLayout items = get(app.screen(), R.id.items);
    for (Order order : orders.history()) {
      if (order.stage() == Stage.PLACED) continue;
      List<Stop> stops = order.stops();
      for (int i = 0; i < stops.size(); i++) {
        int index = i;
        Stop stop = stops.get(i);
        if (!stop.shop.equals(shop)) continue;
        ui.link(
            items,
            "Đơn " + order.code(),
            stop.statusLabel() + " · " + stop.lineIndexes().size() + " dòng món",
            R.drawable.ic_order,
            () -> app.openSellerStop(order.number(), index));
      }
    }
    if (items.getChildCount() == 0) ui.note(ui.card(items), "Chưa có đơn được phân cho sạp này.");
    LinearLayout tools = get(app.screen(), R.id.tools);
    ui.heading(tools, "Quản lý gian hàng", "", null);
    ui.link(
        tools,
        "Hồ sơ gian hàng",
        "Xem và cập nhật thông tin sạp",
        R.drawable.ic_shop,
        () -> app.navigate(SELLER_PROFILE));
    ui.link(
        tools,
        "Danh mục và tồn kho",
        "Thêm, sửa món hoặc cập nhật còn hàng",
        R.drawable.ic_list,
        () -> app.navigate(SELLER_CATALOG));
    ui.link(
        tools,
        "Tiền hàng và chi trả",
        "Xem doanh thu, hoa hồng và biên nhận",
        R.drawable.ic_card,
        () -> app.navigate(SELLER_EARNINGS));
    ui.logoutAction(app.actionFooter(), "Đăng xuất", app::logout);
  }

  public void showStop(Order order, int index, boolean weighing) {
    Stop stop = order.stops().get(index);
    ui.hero(
        get(app.screen(), R.id.hero),
        "Đơn mẫu " + order.code(),
        stop.shop,
        stop.statusLabel() + " · " + order.window(),
        R.drawable.ic_shop);
    LinearLayout items = get(app.screen(), R.id.items), tools = get(app.screen(), R.id.tools);
    if (weighing && stop.state() == ACCEPTED) {
      weighForm(order, index, items, tools);
      return;
    }
    if (!weighing) ui.heading(items, "Đơn của sạp", "", null);
    boolean ready = stop.isReady();
    for (int i : stop.lineIndexes()) {
      LinearLayout card = ui.card(items);
      ui.orderFood(card, order, i, ready);
      if (ready && !order.scalePhotos(i).isEmpty())
        OrderPhotos.showList(ui, card, order.scalePhotos(i), "Ảnh đồng hồ cân");
      else if (ready && order.hasScalePhoto(i)) ui.badge(card, "Có ảnh cân mẫu");
      if (!weighing && order.stage() != Stage.PLACED && order.canReportStock(index, i)) {
        ui.button(
            card,
            "Báo hết hàng",
            () -> {
              app.reportOutOfStock(order, index, i);
              app.navigate(SELLER);
            },
            true);
      }
    }
    switch (stop.state()) {
      case PENDING:
        if (order.stage() == Stage.PLACED) {
          ui.note(ui.card(tools), "Đơn sẽ tự chuyển đến sạp sau khi hệ thống phân đơn.");
        } else {
          ui.note(ui.card(tools), "Kiểm tra danh sách món rồi nhận đơn để bắt đầu cân.");
          ui.button(
              tools,
              "Nhận đơn",
              () -> {
                orders.acceptStop(order, index);
                app.refresh();
              });
        }
        break;
      case ACCEPTED:
        ui.button(tools, "Cân hàng", () -> app.navigate(SELLER_WEIGH));
        break;
      case READY:
        ui.note(ui.card(tools), "Đã chốt cân. Tài xế sẽ thấy món ở điểm lấy này.");
        break;
      case PICKED:
        ui.note(ui.card(tools), "Tài xế đã nhận đủ các món của sạp.");
        break;
      case CANCELLED:
        ui.note(ui.card(tools), "Đơn con này đã hủy.");
        break;
    }
  }

  // gom dữ liệu cân từng món và kiểm tra điều kiện chốt cả đơn con
  private void weighForm(Order order, int stop, LinearLayout items, LinearLayout tools) {
    ui.button(
        tools,
        "Điền cân và giá mẫu",
        () -> {
          orders.fillSampleMeasurements(order, stop);
          app.refresh();
        },
        true);
    LinearLayout footer = app.actionFooter();
    TextView holdNotice =
        ui.body(footer, "Tổng dự kiến vượt khoản tạm giữ mẫu. Chưa thể chốt đơn.");
    Button ready =
        ui.button(
            footer,
            "Đã chuẩn bị xong",
            () -> {
              if (orders.prepareStop(order, stop)) app.navigate(SELLER);
            });
    Runnable updateReady =
        () -> {
          visible(holdNotice, order.exceedsHold());
          ready.setEnabled(order.canReady(stop));
        };
    for (int index : order.stops().get(stop).lineIndexes()) {
      weighLine(ui.card(items), order, stop, index, updateReady);
    }
    updateReady.run();
  }

  // hiển thị ô cân, giá thực tế và ảnh theo loại món
  private void weighLine(
      LinearLayout card, Order order, int stop, int index, Runnable updateReady) {
    Line line = order.line(index);
    ui.food(card, line);
    int grams = order.weighedGrams(index);
    Field weight =
        line.fixedWeight()
            ? null
            : ui.field(
                card,
                "Cân thực tế (g)",
                grams > 0 ? String.valueOf(grams) : "",
                InputType.TYPE_CLASS_NUMBER,
                6,
                false);
    int enteredPrice = order.enteredPrice(index);
    Field price =
        ui.field(
            card,
            "Giá thực tế (đ)",
            enteredPrice > 0 ? String.valueOf(enteredPrice) : "",
            InputType.TYPE_CLASS_NUMBER,
            9,
            false);
    String hint =
        line.fixedWeight() ? "Tổng tiền của số lượng đã đặt." : "Tổng tiền của cả phần đã cân.";
    Runnable updatePriceHint =
        () -> {
          boolean invalid =
              price.entry.length() > 0 && !order.matchesPrice(index, order.enteredPrice(index));
          price.helper(
              invalid
                  ? "Giá theo đơn là "
                      + money(order.expectedPrice(index, order.weighedGrams(index)))
                      + "."
                  : hint,
              invalid,
              ui.color(R.color.muted));
        };
    updatePriceHint.run();
    ui.watch(
        price.entry,
        text -> {
          orders.updateActualPrice(order, stop, index, number(text));
          updatePriceHint.run();
          updateReady.run();
        });
    if (weight != null) {
      showWeightHint(weight, order, index, grams);
      ui.watch(
          weight.entry,
          text -> {
            int value = number(text);
            orders.updateWeight(order, stop, index, value);
            showWeightHint(weight, order, index, value);
            updatePriceHint.run();
            updateReady.run();
          });
    }

    List<String> photos = order.scalePhotos(index);
    if (!line.fixedWeight() && photos.isEmpty())
      ui.note(card, "Cần ảnh đồng hồ cân trước khi chốt món.");
    OrderPhotos.showList(ui, card, photos, "Ảnh đồng hồ cân");
    if (photos.isEmpty()) {
      ui.button(card, "Đính kèm ảnh đồng hồ cân", () -> app.chooseScalePhotos(index, true), true);
    } else {
      if (photos.size() < ImageCategory.SCALE.maxCount()) {
        ui.button(
            card,
            "Thêm ảnh đồng hồ cân (" + photos.size() + "/" + ImageCategory.SCALE.maxCount() + ")",
            () -> app.chooseScalePhotos(index, false),
            true);
      }
      ui.button(card, "Đổi ảnh đồng hồ cân", () -> app.chooseScalePhotos(index, true), true);
    }
  }

  private void showWeightHint(Field field, Order order, int index, int grams) {
    Line line = order.line(index);
    boolean valid = line.validWeight(grams);
    String range = line.minWeight() + "–" + line.maxWeight() + " g";
    String detail;
    if (valid) detail = "Giá theo cân: " + money(order.expectedPrice(index, grams));
    else if (grams > 0) detail = "Cân lệch quá 10%. Cân lại trong khoảng " + range + ".";
    else detail = "Khoảng tự chốt: " + range + ".";
    field.helper(detail, grams > 0 && !valid, ui.color(R.color.muted));
  }

  public void showProfile() {
    if (profileDraft == null) profileDraft = data.sellerFullProfile();
    String[] saved = data.sellerFullProfile();
    LinearLayout hero = get(app.screen(), R.id.hero);
    android.widget.FrameLayout pictures = new android.widget.FrameLayout(app);
    hero.addView(pictures, new LinearLayout.LayoutParams(-1, ui.dp(160)));
    android.widget.ImageView cover = new android.widget.ImageView(app);
    cover.setImageResource(R.drawable.market_fresh_vegetables);
    cover.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
    pictures.addView(cover, new android.widget.FrameLayout.LayoutParams(-1, ui.dp(128)));
    android.widget.ImageView logo = new android.widget.ImageView(app);
    logo.setImageResource(R.drawable.ic_shop);
    logo.setBackgroundResource(R.drawable.bg_mint_pill);
    logo.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
    android.widget.FrameLayout.LayoutParams logoParams =
        new android.widget.FrameLayout.LayoutParams(
            ui.dp(72), ui.dp(72), android.view.Gravity.BOTTOM | android.view.Gravity.START);
    pictures.addView(logo, logoParams);
    OrderPhotos.bindThumbnail(cover, profileDraft[8]);
    OrderPhotos.bindThumbnail(logo, profileDraft[7]);
    LinearLayout photoTools = ui.row(hero, 0);
    ui.smallAction(photoTools, "Đổi logo", () -> app.chooseProfileAsset(ImageCategory.AVATAR));
    ui.smallAction(photoTools, "Đổi ảnh bìa", () -> app.chooseProfileAsset(ImageCategory.COVER));
    ui.badge(hero, "✓ Đã xác minh");
    int reviews = orders.sellerReviewCount(data.accounts().partnerName());
    ui.body(
        hero,
        reviews == 0
            ? "Chưa có đánh giá"
            : "★ "
                + String.format(
                    java.util.Locale.ROOT,
                    "%.1f",
                    orders.sellerRating(data.accounts().partnerName()))
                + " / 5 · "
                + reviews
                + " lượt");
    logo.setClipToOutline(true);
    logo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, "Thông tin sạp");
    String[] labels = {
      "Tên sạp", "Chợ", "Số sạp", "Điện thoại liên hệ", "Giờ mở cửa", "Giới thiệu", "Danh mục bán"
    };
    Field[] fields = new Field[7];
    for (int i = 0; i < fields.length; i++) {
      int type = i == 3 ? InputType.TYPE_CLASS_PHONE : InputType.TYPE_CLASS_TEXT;
      fields[i] = ui.field(card, labels[i], profileDraft[i], type, i == 5 ? 500 : 100, i == 5);
    }
    ui.note(card, "Danh mục bán · chọn một hoặc nhiều nhóm");
    boolean[] categories = new boolean[departments.length];
    for (int i = 0; i < categories.length; i++)
      categories[i] = profileDraft[6].contains(departments[i]);
    for (int i = 0; i < departments.length; i++) {
      final int index = i;
      android.widget.CheckBox choice = new android.widget.CheckBox(app);
      choice.setText(departments[i]);
      choice.setChecked(categories[i]);
      choice.setMinHeight(ui.dp(48));
      card.addView(choice);
      choice.setOnCheckedChangeListener(
          (v, checked) -> {
            categories[index] = checked;
            java.util.List<String> selected = new java.util.ArrayList<>();
            for (int j = 0; j < categories.length; j++)
              if (categories[j]) selected.add(departments[j]);
            fields[6].entry.setText(String.join(", ", selected));
          });
    }
    fields[6].entry.setFocusable(false);
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu hồ sơ",
            () -> {
              data.saveSellerProfile(profileDraft.clone());
              if (!com.example.grocergo.data.RemoteActions.enabled()) {
                profileDraft = null;
                app.back();
              }
            });
    Runnable validate =
        () -> {
          for (int i = 0; i < fields.length; i++) profileDraft[i] = fields[i].value();
          boolean valid =
              !profileDraft[0].isEmpty()
                  && !profileDraft[1].isEmpty()
                  && !profileDraft[2].isEmpty()
                  && com.example.grocergo.data.DemoAccounts.validPhone(profileDraft[3]);
          save.setEnabled(valid && !Arrays.equals(saved, profileDraft));
          fields[3].entry.setError(
              com.example.grocergo.data.DemoAccounts.validPhone(profileDraft[3])
                  ? null
                  : "Số điện thoại gồm 10 số, bắt đầu bằng 0");
        };
    for (Field field : fields) ui.watch(field.entry, v -> validate.run());
    validate.run();
  }

  public void showCatalog() {
    LinearLayout tools = get(app.screen(), R.id.tools);
    ui.heading(
        tools,
        "Mở bán theo ngày",
        "+ Thêm món",
        () -> {
          editingListing = -1;
          app.navigate(SELLER_EDIT);
        });
    ui.choices(
        tools,
        new String[] {"Hôm nay", "Ngày mai"},
        saleOffset,
        index -> {
          saleOffset = index;
          app.refresh();
        });
    Field search = ui.field(tools, "Tìm món", inventoryQuery, InputType.TYPE_CLASS_TEXT, 80, false);
    String[] filters = {
      "Tất cả", "Rau quả", "Thịt cá", "Đồ khô", "Gia vị", "Đang bán", "Ngừng bán"
    };
    ui.button(
        tools,
        filters[catalogFilter] + " ▾",
        () ->
            ui.pick(
                "Lọc danh mục",
                filters,
                catalogFilter,
                index -> {
                  catalogFilter = index;
                  app.refresh();
                }),
        true);
    LinearLayout items = get(app.screen(), R.id.items);
    ui.watch(
        search.entry,
        value -> {
          inventoryQuery = value;
          drawInventory(items);
        });
    drawInventory(items);
  }

  private void drawInventory(LinearLayout items) {
    items.removeAllViews();
    String day = com.example.grocergo.data.SaleDay.date(saleOffset);
    String query = com.example.grocergo.util.Formatters.searchKey(inventoryQuery);
    for (Listing listing : data.sellerListings()) {
      Listing.DailyStock offer = listing.offer(day);
      boolean selling = offer.available && offer.quantity != 0;
      if (!com.example.grocergo.util.Formatters.searchKey(listing.name).contains(query)) continue;
      if (catalogFilter >= 1
          && catalogFilter <= 4
          && listing.department != (catalogFilter == 4 ? 4 : catalogFilter - 1)) continue;
      if (catalogFilter == 5 && !selling || catalogFilter == 6 && selling) continue;
      LinearLayout row = ui.row(items, 4);
      row.setGravity(android.view.Gravity.CENTER_VERTICAL);
      row.setPadding(0, ui.dp(4), 0, ui.dp(4));
      android.widget.ImageView image = new android.widget.ImageView(app);
      image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
      Product product = data.marketProduct(listing.productId);
      if (product != null) ui.productThumbnail(image, product.image);
      else image.setImageResource(R.drawable.ic_shop);
      row.addView(image, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));
      OrderPhotos.bindThumbnail(image, listing.photo);
      image.setContentDescription("Đổi ảnh " + listing.name);
      image.setOnClickListener(v -> app.chooseListingPhoto(listing.id));
      LinearLayout info = new LinearLayout(app);
      info.setOrientation(LinearLayout.VERTICAL);
      info.setPadding(ui.dp(8), 0, 0, 0);
      row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
      ui.body(info, listing.name);
      ui.note(
          info,
          departments[listing.department] + " · " + money(offer.price) + " / " + listing.unit);
      String stock =
          offer.quantity < 0
              ? "Chưa nhập tồn kho"
              : listing.unit.equals("kg")
                  ? com.example.grocergo.util.Formatters.weight(offer.quantity)
                  : offer.quantity + " " + listing.unit;
      android.widget.TextView status =
          ui.note(info, (selling ? "Còn hàng · " : "Ngừng bán · ") + stock);
      status.setTextColor(
          ui.color(
              !selling
                  ? R.color.price_ink
                  : offer.quantity >= 0 && offer.quantity <= offer.lowStock
                      ? R.color.price_ink
                      : R.color.forest));
      if (offer.updatedAt > 0) {
        ui.note(
            info,
            "Cập nhật "
                + new java.text.SimpleDateFormat("HH:mm dd/MM", java.util.Locale.ROOT)
                    .format(new java.util.Date(offer.updatedAt))
                + (offer.price == offer.previousPrice
                    ? ""
                    : " · "
                        + (offer.price > offer.previousPrice ? "+" : "")
                        + money(offer.price - offer.previousPrice)));
      }
      android.widget.Switch toggle = new android.widget.Switch(app);
      toggle.setChecked(selling);
      toggle.setMinWidth(ui.dp(48));
      toggle.setMinHeight(ui.dp(48));
      toggle.setContentDescription("Mở bán " + listing.name);
      row.addView(toggle);
      toggle.setOnCheckedChangeListener(
          (button, value) -> {
            data.saveDailyListing(listing, day, offer.price, value, offer.quantity, offer.lowStock);
          });
      row.addView(
          ui.icon(
              row,
              R.drawable.ic_edit,
              "Sửa " + listing.name,
              () -> {
                editingListing = listing.id;
                app.navigate(SELLER_EDIT);
              }),
          new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
      if (!selling) image.setAlpha(.45f);
      ui.divider(items);
    }
    if (items.getChildCount() == 0)
      ui.emptyState(
          items,
          R.drawable.ic_search,
          "Chưa có món phù hợp",
          "Thử đổi từ khóa hoặc bộ lọc.",
          "Xóa bộ lọc",
          () -> {
            inventoryQuery = "";
            catalogFilter = 0;
            app.refresh();
          });
  }

  public void showListingEditor() {
    Listing listing = data.listing(editingListing);
    String day = com.example.grocergo.data.SaleDay.date(saleOffset);
    Listing.DailyStock offer = listing == null ? null : listing.offer(day);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, (listing == null ? "Thêm món" : "Sửa món") + " · " + day);
    Field name =
        ui.field(
            card,
            "Tên món",
            listing == null ? "" : listing.name(),
            InputType.TYPE_CLASS_TEXT,
            100,
            false);
    IntSupplier department =
        ui.choiceButton(card, "Danh mục", departments, listing == null ? 0 : listing.department());
    String[] units = listingUnits(listing);
    int currentUnit = listing == null ? 0 : Arrays.asList(units).indexOf(listing.unit());
    IntSupplier unit = ui.choiceButton(card, "Đơn vị bán", units, currentUnit);
    Field price =
        ui.field(
            card,
            "Giá mỗi đơn vị (đ)",
            offer == null ? "" : String.valueOf(offer.price),
            InputType.TYPE_CLASS_NUMBER,
            8,
            false);
    if (listing != null
        && listing.department == 1
        && listing.name.startsWith("Cá ")
        && (listing.fishMode.isEmpty() || listing.fishMode.equals("kg")))
      ui.button(card, "Thiết lập cách mua cá", () -> fishOptions(listing, day), true);
    Field brand =
        ui.field(
            card,
            "Thương hiệu (nếu có)",
            listing == null ? "" : listing.brand,
            InputType.TYPE_CLASS_TEXT,
            80,
            false);
    Field pack =
        ui.field(
            card,
            "Quy cách đóng gói · ví dụ 500 ml",
            listing == null ? "" : listing.packSize,
            InputType.TYPE_CLASS_TEXT,
            80,
            false);
    Field quantity =
        ui.field(
            card,
            "Tồn kho (g cho kg; số lượng cho đơn vị khác)",
            offer == null || offer.quantity < 0 ? "" : String.valueOf(offer.quantity),
            InputType.TYPE_CLASS_NUMBER,
            7,
            false);
    Field low =
        ui.field(
            card,
            "Cảnh báo sắp hết (cùng đơn vị tồn)",
            offer == null ? "1" : String.valueOf(offer.lowStock),
            InputType.TYPE_CLASS_NUMBER,
            7,
            false);
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu món",
            () -> {
              if (data.saveListingFull(
                  listing == null ? -1 : listing.id,
                  name.value(),
                  number(price.value()),
                  department.getAsInt(),
                  units[unit.getAsInt()],
                  brand.value(),
                  pack.value(),
                  day,
                  number(quantity.value()),
                  number(low.value()))) app.navigate(SELLER_CATALOG);
              else
                name.entry.setError(
                    "Sạp đã có món này với cùng đơn vị bán hoặc dữ liệu chưa hợp lệ.");
            });
    Runnable validate =
        () ->
            save.setEnabled(
                !name.value().isEmpty()
                    && number(price.value()) > 0
                    && !quantity.value().isEmpty()
                    && !low.value().isEmpty()
                    && number(quantity.value()) <= 1000000
                    && number(low.value()) <= 1000000);
    for (Field field : new Field[] {name, price, quantity, low})
      ui.watch(field.entry, v -> validate.run());
    validate.run();
  }

  private void fishOptions(Listing listing, String day) {
    LinearLayout form = (LinearLayout) ui.inflate(R.layout.view_stack, null);
    form.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(16));
    android.widget.CheckBox kg = new android.widget.CheckBox(app);
    kg.setText("Bán theo kg");
    kg.setChecked(listing.offer(day).available);
    kg.setMinHeight(ui.dp(48));
    form.addView(kg);
    ui.title(form, "Theo con · nhập cỡ được bán (g)");
    ui.note(
        form, "Để trống nếu không bán cỡ đó. Giá theo kg của sạp, quyết toán bằng cân thực tế.");
    Field[] sizes = new Field[3];
    String[] sizeLabels = {"Nhỏ", "Vừa", "Lớn"};
    for (int i = 0; i < 3; i++)
      sizes[i] = ui.field(form, sizeLabels[i] + " (g)", "", InputType.TYPE_CLASS_NUMBER, 4, false);
    android.widget.CheckBox large = new android.widget.CheckBox(app);
    large.setText("Cá lớn · cho phép bán theo phần");
    large.setMinHeight(ui.dp(48));
    form.addView(large);
    String[] cuts = {"Đầu", "Khúc giữa", "Đuôi", "Phi lê"};
    Field[] prices = new Field[4];
    for (int i = 0; i < 4; i++)
      prices[i] =
          ui.field(
              form,
              cuts[i] + " (đ/kg, bỏ trống để tắt)",
              "",
              InputType.TYPE_CLASS_NUMBER,
              8,
              false);
    String family = listing.fishFamily.isEmpty() ? listing.name : listing.fishFamily;
    for (Listing variant : data.sellerListings())
      if (variant.fishFamily.equals(family) && variant.offer(day).available) {
        int size = Arrays.asList(sizeLabels).indexOf(variant.fishSize),
            part = Arrays.asList(cuts).indexOf(variant.fishSize);
        if (variant.fishMode.equals("whole") && size >= 0)
          sizes[size].entry.setText(Integer.toString(variant.fishGrams));
        if (variant.fishMode.equals("portion") && part >= 0) {
          large.setChecked(true);
          prices[part].entry.setText(Integer.toString(variant.offer(day).price));
        }
      }
    android.widget.ScrollView scroll = new android.widget.ScrollView(app);
    scroll.addView(form);
    android.app.AlertDialog dialog =
        new android.app.AlertDialog.Builder(app)
            .setTitle("Cách mua cá")
            .setView(scroll)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu", null)
            .show();
    Button save = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
    save.setOnClickListener(
        v -> {
          try {
            org.json.JSONArray whole = new org.json.JSONArray(), parts = new org.json.JSONArray();
            for (Field f : sizes) whole.put(number(f.value()));
            for (Field f : prices) parts.put(number(f.value()));
            org.json.JSONObject config =
                new org.json.JSONObject()
                    .put("kg", kg.isChecked())
                    .put("large", large.isChecked())
                    .put("sizes", whole)
                    .put("parts", parts);
            if (data.configureFish(listing.id, day, config)) {
              dialog.dismiss();
              app.navigate(SELLER_CATALOG);
            } else
              android.widget.Toast.makeText(
                      app,
                      "Chọn ít nhất một kiểu bán; cỡ cá từ 100 đến 5.000 g.",
                      android.widget.Toast.LENGTH_LONG)
                  .show();
          } catch (org.json.JSONException e) {
            android.widget.Toast.makeText(
                    app, "Chưa lưu được cách mua cá.", android.widget.Toast.LENGTH_SHORT)
                .show();
          }
        });
  }

  private String[] listingUnits(Listing listing) {
    if (listing == null || Arrays.asList(standardUnits).contains(listing.unit()))
      return standardUnits;
    String[] units = Arrays.copyOf(standardUnits, standardUnits.length + 1);
    units[units.length - 1] = listing.unit();
    return units;
  }

  public void showEarnings() {
    String seller = data.accounts().partnerName();
    int count = 0, gross = 0, fee = 0, refund = 0;
    for (Order order : orders.history())
      if (order.isDelivered()) {
        boolean hasSeller = false;
        int orderGoods = 0;
        for (int i = 0; i < order.lineCount(); i++) {
          if (order.isCancelledLine(i) || !seller.equals(order.assignedShop(i))) continue;
          hasSeller = true;
          orderGoods += order.actual(i);
        }
        if (hasSeller) {
          count++;
          gross += orderGoods;
          fee += order.commission(orderGoods);
          refund += order.shopRefund(seller);
        }
      }
    int net = gross - fee - refund;
    ui.hero(
        get(app.screen(), R.id.hero),
        "Đối soát mẫu",
        money(net),
        count + " đơn đã hoàn tất",
        R.drawable.ic_card);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, "Theo gian hàng");
    if (count > 0) ui.price(card, seller, gross, false);
    ui.divider(card);
    ui.price(card, "Hoa hồng", fee, false);
    if (refund > 0) ui.price(card, "Khấu trừ hoàn tiền", refund, false);
    ui.price(card, "Doanh thu sau khấu trừ", net, false);
    DemoOrders.Payout payout = orders.payouts().get(seller);
    ui.price(card, "Số dư chờ chi", payout == null ? 0 : payout.balance(), true);
  }
}
