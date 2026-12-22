package com.example.grocergo.ui.customer;

import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;
import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.searchKey;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// hiển thị danh mục mua hàng, chi tiết món và bảng thêm nhanh
public final class ShopScreen {
  private static final int[] CATEGORIES = {PRODUCE, MEAT, DRY_GOODS, SEASONING};
  private static final int[] DEPARTMENT_IMAGES = {
    R.drawable.ic_list,
    R.drawable.market_tomato,
    R.drawable.market_fish,
    R.drawable.market_rice,
    R.drawable.ic_shop,
    R.drawable.market_cooking_oil
  };
  private static final int SHELF_LIMIT = 8;
  private static final String[] NUTRITION_LABELS = {"Năng lượng", "Tinh bột", "Đạm", "Chất béo"};
  private static final int[] NUTRITION_ICONS = {
    R.drawable.ic_nutrition_energy, R.drawable.ic_nutrition_carbs,
    R.drawable.ic_nutrition_protein, R.drawable.ic_nutrition_fat
  };
  private final MarketViews ui;
  private final DemoStore data;
  private final MainActivity app;
  private final MealSuggestions meals;
  private final String[] departments = departments();
  private List<Product> availableProducts;
  private int productId = 1, productQuantity, department;
  private String productNote = "", query = "";
  private boolean expanded;

  public ShopScreen(MarketViews ui, DemoStore data, MainActivity app, MealSuggestions meals) {
    this.ui = ui;
    this.data = data;
    this.app = app;
    this.meals = meals;
  }

  public void restoreState(Bundle state) {
    productId = state.getInt("product", 1);
    productQuantity = state.getInt("purchaseAmount");
    productNote = state.getString("productNote", "");
    department = state.getInt("department");
    expanded = state.getBoolean("expanded");
    query = state.getString("query", "");
  }

  public void saveState(Bundle state) {
    state.putInt("product", productId);
    state.putInt("purchaseAmount", productQuantity);
    state.putString("productNote", productNote);
    state.putInt("department", department);
    state.putBoolean("expanded", expanded);
    state.putString("query", query);
  }

  public void resetCatalog() {
    department = 0;
    expanded = false;
    query = "";
  }

  public boolean hasCatalogSelection() {
    return expanded || !query.isEmpty() || department != 0;
  }

  public void selectProduct(int id) {
    productId = id;
    Product item = data.marketProduct(id);
    productQuantity = item == null ? 1 : defaultAmount(item);
    productNote = "";
  }

  public void showCatalog() {
    availableProducts = data.marketCatalog();
    text(app.screen(), R.id.shop_street, data.address().street);
    get(app.screen(), R.id.shop_pin).setOnClickListener(v -> app.addresses());
    get(app.screen(), R.id.shop_address).setOnClickListener(v -> app.addresses());
    get(app.screen(), R.id.shop_order_updates).setOnClickListener(v -> app.orders());

    EditText search = get(app.screen(), R.id.search);
    search.setSaveEnabled(false);
    search.setText(query);
    search.setOnEditorActionListener(
        (view, action, event) -> {
          if (action != EditorInfo.IME_ACTION_SEARCH) return false;
          dismissSearch(search);
          return true;
        });
    ui.watch(
        search,
        value -> {
          query = value;
          drawProducts(false);
        });
    get(app.screen(), R.id.search_filter).setOnClickListener(v -> showDepartmentFilter(search));
    get(app.screen(), R.id.department_chip).setOnClickListener(v -> selectDepartment(0));
    get(app.screen(), R.id.query_chip)
        .setOnClickListener(
            v -> {
              if (search.hasFocus()) dismissSearch(search);
              search.setText("");
            });
    get(app.screen(), R.id.banner_action).setOnClickListener(v -> selectDepartment(PRODUCE));
    ui.note(
        get(app.screen(), R.id.shelf_heading),
        "Mở bán hôm nay · " + com.example.grocergo.data.SaleDay.date(0));
    bindCategories();
    meals.bindBanner(get(app.screen(), R.id.meal_banner));
    DailyShops.bind(
        ui, get(app.screen(), R.id.daily_shop_cards), data.marketStockByShop(), app::detail);
    drawProducts(true);
  }

  private void dismissSearch(EditText search) {
    ((InputMethodManager) search.getContext().getSystemService(Context.INPUT_METHOD_SERVICE))
        .hideSoftInputFromWindow(search.getWindowToken(), 0);
    search.clearFocus();
  }

  private void selectDepartment(int department) {
    this.department = department;
    expanded = false;
    updateSelectedCategory();
    drawProducts(true);
  }

  // chọn danh mục trong bảng lọc và áp dụng ngay khi chạm
  private void showDepartmentFilter(EditText search) {
    if (search.hasFocus()) dismissSearch(search);
    View panel = ui.inflate(R.layout.view_department_filter, null);
    LinearLayout options = get(panel, R.id.items);
    Dialog dialog = ui.showBottomSheet(panel, "Lọc danh mục");
    get(panel, R.id.close).setOnClickListener(v -> dialog.dismiss());
    for (int index = 0; index < departments.length; index++) {
      int category = index;
      View option = ui.inflate(R.layout.view_department_choice, options);
      boolean selected = category == department;
      option.setSelected(selected);
      get(option, R.id.choice_check).setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
      bindDepartment(option, category);
      option.setOnClickListener(
          v -> {
            dialog.dismiss();
            selectDepartment(category);
          });
      ui.append(options, option, index == 0 ? 0 : 6);
    }
  }

  private void bindDepartment(View item, int category) {
    ImageView image = get(item, R.id.photo);
    int resource = DEPARTMENT_IMAGES[category];
    if (resource == R.drawable.ic_list || resource == R.drawable.ic_shop)
      image.setImageResource(resource);
    else ui.productThumbnail(image, resource);
    text(item, R.id.label, departments[category]);
    item.setContentDescription(departments[category]);
  }

  private void bindCategories() {
    LinearLayout row = get(app.screen(), R.id.categories);
    for (int i = 0; i < CATEGORIES.length; i++) {
      int category = CATEGORIES[i];
      View item = ui.inflate(R.layout.view_category, row);
      bindDepartment(item, category);
      LinearLayout.LayoutParams slot =
          new LinearLayout.LayoutParams(
              CATEGORIES.length > 4 ? ui.dp(80) : 0,
              ViewGroup.LayoutParams.MATCH_PARENT,
              CATEGORIES.length > 4 ? 0 : 1);
      if (i < CATEGORIES.length - 1) slot.setMarginEnd(ui.dp(12));
      row.addView(item, slot);
      item.setOnClickListener(v -> selectDepartment(department == category ? 0 : category));
    }
    updateSelectedCategory();
  }

  private void updateSelectedCategory() {
    LinearLayout row = get(app.screen(), R.id.categories);
    for (int i = 0; i < CATEGORIES.length; i++) {
      View item = row.getChildAt(i);
      boolean selected = department == CATEGORIES[i];
      item.setSelected(selected);
      MarketViews.<TextView>get(item, R.id.label)
          .setTextColor(ui.color(selected ? R.color.market_dark : R.color.ink));
    }
  }

  private void drawProducts(boolean animateResults) {
    View results = get(app.screen(), R.id.shop_results);
    results.animate().cancel();
    results.setAlpha(1f);
    results.setTranslationY(0f);

    String query = searchKey(this.query.trim());
    boolean home = query.isEmpty() && department == 0;
    boolean shelf = home && !expanded;
    bindShopHeading(query, home, shelf);
    updateFilterChips(!query.isEmpty());
    showProductResults(filterProducts(query), shelf);
    LinearLayout dailyCards = get(app.screen(), R.id.daily_shop_cards);
    visible(get(app.screen(), R.id.daily_shops), shelf && dailyCards.getChildCount() > 0);
    if (animateResults) {
      results.setAlpha(.8f);
      results.setTranslationY(ui.dp(5));
      results.animate().alpha(1f).translationY(0f).setDuration(180L).start();
    }
  }

  // lọc món theo danh mục và từ khóa, mỗi nhóm thịt hiện một thẻ
  private List<Product> filterProducts(String query) {
    List<Product> matches = new ArrayList<>();
    Set<String> groups = new HashSet<>();
    for (Product product : availableProducts) {
      if (department != 0 && product.department != department) continue;
      String group = product.meatGroup();
      if (!searchKey(product.name + " " + group).contains(query)) continue;
      if (group.isEmpty() || groups.add(group)) matches.add(product);
    }
    return matches;
  }

  private void bindShopHeading(String query, boolean home, boolean shelf) {
    LinearLayout heading = get(app.screen(), R.id.shelf_heading);
    heading.removeAllViews();
    visible(get(app.screen(), R.id.banner), shelf);
    visible(get(app.screen(), R.id.meal_banner), shelf);
    String title =
        !query.isEmpty()
            ? "Kết quả tìm kiếm"
            : department != 0 ? departments[department] : expanded ? "Tất cả món" : "Gợi ý hôm nay";
    ui.heading(
        heading,
        title,
        expanded ? "Thu gọn" : "Xem tất cả",
        home
            ? () -> {
              expanded = !expanded;
              drawProducts(true);
            }
            : null);
    visible(get(app.screen(), R.id.shelf_scroll), shelf);
  }

  private void showProductResults(List<Product> products, boolean shelf) {
    LinearLayout items = get(app.screen(), R.id.items), strip = get(app.screen(), R.id.shelf);
    items.removeAllViews();
    strip.removeAllViews();
    if (products.isEmpty()) {
      if (!data.hasDeliveryCoverage())
        ui.emptyState(
            items,
            R.drawable.ic_pin,
            "Địa chỉ này chưa hỗ trợ giao hàng",
            "Chọn địa chỉ trong khu vực đang mở.",
            "Đổi địa chỉ",
            app::addresses);
      else
        ui.emptyState(
            items,
            R.drawable.ic_search,
            "Không có món phù hợp",
            "Thử đổi từ khóa hoặc chọn danh mục khác.",
            "Xóa bộ lọc",
            app::shop);
    } else if (!shelf) {
      showProductGrid(items, products);
    } else {
      int featured = Math.min(SHELF_LIMIT, products.size());
      for (int i = 0; i < featured; i++) {
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(ui.dp(156), ViewGroup.LayoutParams.WRAP_CONTENT);
        if (i < featured - 1) p.setMarginEnd(ui.dp(12));
        strip.addView(productTile(strip, products.get(i)), p);
      }
      if (featured < products.size()) {
        ui.heading(items, "Khám phá thêm", "", null);
        showProductGrid(items, products.subList(featured, Math.min(featured + 4, products.size())));
      }
    }
  }

  private void showProductGrid(LinearLayout items, List<Product> products) {
    LinearLayout row = null;
    for (int i = 0; i < products.size(); i++) {
      if (i % 2 == 0) row = ui.row(items, 9);
      LinearLayout.LayoutParams p =
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
      if (i % 2 == 0) p.setMarginEnd(ui.dp(8));
      row.addView(productTile(row, products.get(i)), p);
    }
    if (products.size() % 2 == 1 && row != null)
      row.addView(new View(items.getContext()), new LinearLayout.LayoutParams(0, 1, 1));
  }

  private void updateFilterChips(boolean hasQuery) {
    TextView departmentChip = get(app.screen(), R.id.department_chip);
    TextView queryChip = get(app.screen(), R.id.query_chip);
    boolean hasDepartment = department != 0;
    visible(get(app.screen(), R.id.active_filter_bar), hasDepartment || hasQuery);
    visible(departmentChip, hasDepartment);
    visible(queryChip, hasQuery);
    if (hasDepartment) {
      String name = departments[department];
      departmentChip.setText(name);
      departmentChip.setContentDescription("Bỏ lọc danh mục " + name);
    }
    if (hasQuery) {
      String keyword = query.trim();
      queryChip.setText(keyword);
      queryChip.setContentDescription("Xóa từ khóa " + keyword);
    }
  }

  private View productTile(LinearLayout parent, Product item) {
    View tile = ui.inflate(R.layout.view_product, parent);
    ui.productThumbnail(get(tile, R.id.photo), item.image);
    com.example.grocergo.ui.common.OrderPhotos.bindThumbnail(get(tile, R.id.photo), item.photo);
    String group = item.meatGroup();
    boolean grouped = !group.isEmpty();
    String name = grouped ? group : item.name;
    text(tile, R.id.label, name);
    String origin = item.origin.equals("Theo gian hàng") ? "" : item.origin;
    String note = grouped ? "Chọn phần thịt" : origin;
    note =
        (item.brand.isEmpty() ? "" : item.brand + " · ")
            + (item.packSize.isEmpty() ? note : item.packSize);
    text(tile, R.id.note, note);
    visible(get(tile, R.id.note), !note.isEmpty());
    text(
        tile,
        R.id.amount,
        grouped ? "Xem giá từng phần" : money(item.price) + " / " + item.priceUnit());
    if (grouped)
      MarketViews.<TextView>get(tile, R.id.amount).setTextColor(ui.color(R.color.market_dark));
    View add = get(tile, R.id.add);
    add.setContentDescription(grouped ? "Chọn phần cho " + name : "Thêm nhanh " + name);
    add.setOnClickListener(v -> quickAdd(item));
    tile.setOnClickListener(v -> app.detail(item.id));
    return tile;
  }

  private int defaultAmount(Product item) {
    return item.fishMode.equals("whole") ? item.fishGrams : item.byWeight() ? 0 : 1;
  }

  private List<Product> variants(Product item) {
    List<Product> parts = new ArrayList<>();
    String group = item.meatGroup();
    if (!group.isEmpty()) {
      for (Product part : availableProducts) if (group.equals(part.meatGroup())) parts.add(part);
    }
    return parts;
  }

  // cho chọn phần thịt đang giao được và hiện giá của từng phần
  private void choosePart(
      LinearLayout target, Product item, java.util.function.Consumer<Product> choose) {
    List<Product> parts = variants(item);
    if (parts.isEmpty()) return;
    if (!item.fishFamily.isEmpty()) {
      List<String> modes = new ArrayList<>();
      for (Product p : parts) if (!modes.contains(p.fishMode)) modes.add(p.fishMode);
      String[] modeLabels = new String[modes.size()];
      for (int i = 0; i < modes.size(); i++)
        modeLabels[i] =
            modes.get(i).equals("whole")
                ? "Theo con"
                : modes.get(i).equals("portion") ? "Theo phần" : "Theo kg";
      ui.choices(
          target,
          modeLabels,
          modes.indexOf(item.fishMode),
          index -> {
            for (Product p : parts)
              if (p.fishMode.equals(modes.get(index))) {
                choose.accept(p);
                break;
              }
          });
      parts.removeIf(p -> !p.fishMode.equals(item.fishMode));
    }
    final List<Product> choices = parts;
    String[] labels = new String[parts.size()];
    int selected = 0;
    for (int i = 0; i < parts.size(); i++) {
      Product part = parts.get(i);
      if (part.id == item.id) selected = i;
      labels[i] = part.name + " · " + money(part.price) + " / " + part.priceUnit();
    }
    int current = selected;
    ui.link(
        target,
        item.fishFamily.isEmpty() ? "Phần thịt" : "Chọn cỡ / phần",
        item.name,
        R.drawable.ic_list,
        () ->
            ui.pick(item.meatGroup(), labels, current, index -> choose.accept(choices.get(index))));
  }

  private void quickAdd(Product item) {
    EditText search = get(app.screen(), R.id.search);
    if (search.hasFocus()) dismissSearch(search);
    View panel = ui.inflate(R.layout.view_quick_add, null);
    EditText note = ui.lineNoteField(get(panel, R.id.quick_note), "");
    Dialog dialog = ui.showBottomSheet(panel, "Thêm món vào giỏ");
    get(panel, R.id.quick_close).setOnClickListener(v -> dialog.dismiss());
    bindQuickAmount(panel, item, note, dialog);
  }

  // cập nhật khối lượng, giá và nút thêm khi khách đổi phần thịt hoặc nhập số
  private void bindQuickAmount(View panel, Product item, EditText note, Dialog dialog) {
    text(panel, R.id.label, item.name);
    text(panel, R.id.note, money(item.price) + " / " + item.priceUnit());
    MarketViews.<ImageView>get(panel, R.id.photo).setImageResource(item.image);
    LinearLayout options = get(panel, R.id.quick_options);
    options.removeAllViews();
    choosePart(options, item, part -> bindQuickAmount(panel, part, note, dialog));
    int max = data.cartRoom(item.id);
    Button add = get(panel, R.id.quick_add);
    int[] amount = {defaultAmount(item)};
    updateAddButton(add, item, amount[0], max);
    if (max > 0)
      bindAmount(
          options,
          item,
          amount[0],
          () -> max,
          value -> {
            amount[0] = value;
            updateAddButton(add, item, value, max);
          });
    bindFishPreparation(options, item, note);
    add.setOnClickListener(
        v -> {
          if (app.addToCart(
              item.id, amount[0], purchaseNote(item, amount[0], note.getText().toString()))) {
            dialog.dismiss();
            app.updateCustomerTabs();
          }
        });
  }

  // dựng chi tiết món và giới hạn số lượng theo chỗ còn lại trong giỏ
  public void showProduct() {
    availableProducts = data.marketCatalog();
    Product item = data.marketProduct(productId);
    if (item == null) {
      ui.emptyState(
          get(app.screen(), R.id.items),
          R.drawable.ic_search,
          "Món không còn bán",
          "Chọn món khác tại Đi chợ.",
          "Đi chợ",
          app::shop);
      return;
    }
    bindProductOverview(item);

    int max = item.price > 0 ? data.cartRoom(item.id) : 0;
    productQuantity = Math.max(defaultAmount(item), Math.min(productQuantity, max));
    Button add = bindProductActions(item, max);
    LinearLayout options = ui.card(get(app.screen(), R.id.tools));
    choosePart(
        options,
        item,
        part -> {
          productId = part.id;
          productQuantity = defaultAmount(part);
          app.refresh();
        });
    if (max > 0)
      PurchaseAmount.bind(
          ui,
          options,
          item,
          productQuantity,
          () -> max,
          value -> {
            productQuantity = value;
            updateAddButton(add, item, value, max);
          });
    if (item.price > 0) {
      EditText notes = ui.lineNoteField(options, productNote);
      ui.watch(notes, value -> productNote = value);
      bindFishPreparation(options, item, notes);
    }
    LinearLayout description = ui.card(get(app.screen(), R.id.tools));
    ui.title(description, "Mô tả");
    ui.note(description, item.description);
  }

  private void bindProductOverview(Product p) {
    MarketViews.<ImageView>get(app.screen(), R.id.detail_photo).setImageResource(p.image);
    com.example.grocergo.ui.common.OrderPhotos.bindThumbnail(
        get(app.screen(), R.id.detail_photo), p.photo);
    LinearLayout heading = get(app.screen(), R.id.hero);
    View details = ui.inflate(R.layout.view_product_heading, heading);
    text(details, R.id.label, p.name);
    boolean available = p.price > 0;
    visible(get(details, R.id.note), !available);
    visible(get(details, R.id.detail_price), available);
    if (available) {
      text(details, R.id.detail_price_label, "Ước tính / " + p.priceUnit());
      text(details, R.id.amount, money(p.price));
    } else text(details, R.id.note, "Chưa giao đến địa chỉ đã chọn");
    ui.append(heading, details, 2);
    LinearLayout facts = get(app.screen(), R.id.items);
    ui.heading(facts, "Thông tin sản phẩm", "", null);
    LinearLayout info = ui.card(facts);
    ui.title(info, "Thông tin cơ bản");
    productFact(info, R.drawable.ic_list, "Danh mục", departments[p.department]);
    productFact(info, R.drawable.ic_pin, "Xuất xứ", p.origin);
    productFact(info, R.drawable.ic_shop, "Thương hiệu", p.brand);
    productFact(info, R.drawable.ic_cart, "Đóng gói", p.packSize);
    ui.note(heading, data.sellerCount(p.id) + " sạp đang bán hôm nay");
    long updated = data.productUpdatedAt(p.id);
    if (updated == 0) ui.note(heading, "Giá khởi tạo · sạp chưa cập nhật hôm nay");
    if (updated > 0)
      ui.note(
          heading,
          "Cập nhật · "
              + new java.text.SimpleDateFormat("HH:mm dd/MM", Locale.ROOT)
                  .format(new java.util.Date(updated)));
    productFact(
        info,
        R.drawable.ic_cart,
        "Quy cách bán",
        p.byWeight() ? "Theo cân · " + p.priceUnit() : "Theo " + p.unit);
    ui.title(info, "Bảo quản");
    productFact(info, R.drawable.ic_clock, "Bảo quản", p.storage);
    if (!p.infoSource.isEmpty()) ui.sourceLink(info, "Nguồn thông tin và ảnh bao bì", p.infoSource);
    if (!p.photoCredit.isEmpty()) ui.note(info, p.photoCredit);
    if (p.details == null) return;
    productFact(info, R.drawable.ic_clock, "Dùng tốt nhất", p.details.shelfLife);
    productFact(info, R.drawable.ic_leaf, "Mùa vụ", p.details.season);
    if (!p.details.shoppingTip.isEmpty() || !p.details.servingIdea.isEmpty())
      ui.title(info, "Hướng dẫn");
    if (!p.details.shoppingTip.isEmpty()) {
      ui.body(info, "Chọn và sơ chế");
      ui.note(info, p.details.shoppingTip);
    }
    if (!p.details.servingIdea.isEmpty()) {
      ui.body(info, "Gợi ý món ăn");
      for (String idea : p.details.servingIdea.split(",")) ui.badge(info, idea.trim());
    }
    if (p.details.nutrition != null) showNutrition(facts, p.details.nutrition);
  }

  // hiển thị bốn chỉ số theo 100 g, chỉ khi món có dữ liệu
  private void showNutrition(LinearLayout target, Nutrition nutrition) {
    ui.heading(target, "Giá trị dinh dưỡng / 100 g", "", null);
    NumberFormat number = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
    String[] values = {
      nutrition.calories + " kcal",
      number.format(nutrition.carbs) + " g",
      number.format(nutrition.protein) + " g",
      number.format(nutrition.fat) + " g"
    };
    LinearLayout row = ui.row(target, 0);
    for (int i = 0; i < values.length; i++) {
      View cell = ui.inflate(R.layout.view_nutrition_item, row);
      MarketViews.<ImageView>get(cell, R.id.glyph).setImageResource(NUTRITION_ICONS[i]);
      text(cell, R.id.label, NUTRITION_LABELS[i]);
      text(cell, R.id.amount, values[i]);
      LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) cell.getLayoutParams();
      if (i < values.length - 1) params.setMarginEnd(ui.dp(6));
      row.addView(cell, params);
    }
  }

  private Button bindProductActions(Product item, int max) {
    View footer = app.actionFooter(R.layout.view_product_actions);
    Button add = get(footer, R.id.detail_add);
    updateAddButton(add, item, productQuantity, max);
    add.setOnClickListener(
        v -> {
          if (app.addToCart(
              item.id, productQuantity, purchaseNote(item, productQuantity, productNote)))
            productNote = "";
          app.refresh();
        });
    View cart = get(footer, R.id.detail_cart);
    visible(cart, !data.cartLines().isEmpty());
    cart.setOnClickListener(v -> app.cart());
    return add;
  }

  private void updateAddButton(Button button, Product item, int amount, int max) {
    boolean valid = amount > 0 && amount <= max;
    button.setEnabled(valid);
    if (valid)
      button.setText(
          "Thêm vào giỏ · "
              + (item.fishMode.isEmpty() ? "" : "~")
              + money(item.estimatedTotal(amount)));
    else if (max == 0) button.setText(item.price == 0 ? "Chưa giao được" : "Đã đạt giới hạn");
    else button.setText("Nhập khối lượng");
  }

  private void bindAmount(
      LinearLayout target,
      Product item,
      int initial,
      java.util.function.IntSupplier maximum,
      java.util.function.IntConsumer changed) {
    if (!item.fishMode.equals("whole")) {
      PurchaseAmount.bind(ui, target, item, initial, maximum, changed);
      return;
    }
    int limit = maximum.getAsInt() / item.fishGrams;
    if (limit < 1) {
      ui.note(target, "Không đủ số lượng cho một con ở cỡ này.");
      return;
    }
    ui.title(target, "Số con · cỡ " + item.fishSize + " (~" + item.fishGrams + " g/con)");
    Product counter =
        new Product(
            item.id,
            item.name,
            item.department,
            item.image,
            item.estimatedTotal(item.fishGrams),
            1,
            "con",
            item.shop,
            item.origin,
            item.storage,
            item.description,
            new String[] {"Để nguyên"},
            new int[] {0});
    ui.quantity(
        target,
        counter,
        Math.max(1, initial / item.fishGrams),
        limit,
        count -> changed.accept(count * item.fishGrams));
    ui.note(target, "Giá ước tính, quyết toán theo cân thực tế.");
  }

  private String purchaseNote(Product item, int grams, String note) {
    return (item.fishMode.equals("whole")
            ? grams / item.fishGrams + " con, cỡ " + item.fishSize + " · "
            : "")
        + note;
  }

  private void bindFishPreparation(LinearLayout target, Product item, EditText note) {
    if (item.fishFamily.isEmpty()) return;
    ui.title(target, "Sơ chế");
    String[] labels = {"Làm sạch", "Đánh vảy", "Cắt khúc"};
    boolean[] selected = new boolean[labels.length];
    for (int i = 0; i < labels.length; i++)
      selected[i] = note.getText().toString().contains(labels[i]);
    for (int i = 0; i < labels.length; i++) {
      final int index = i;
      android.widget.CheckBox choice = new android.widget.CheckBox(app);
      choice.setText(labels[i]);
      choice.setChecked(selected[i]);
      choice.setMinHeight(ui.dp(48));
      target.addView(choice);
      choice.setOnCheckedChangeListener(
          (v, checked) -> {
            selected[index] = checked;
            List<String> prep = new ArrayList<>();
            for (int j = 0; j < labels.length; j++) if (selected[j]) prep.add(labels[j]);
            String free = note.getText().toString().split(" · Sơ chế:", 2)[0];
            note.setText(free + (prep.isEmpty() ? "" : " · Sơ chế: " + String.join(", ", prep)));
          });
    }
  }

  private void productFact(LinearLayout info, int icon, String label, String value) {
    if (value.isEmpty()) return;
    ui.divider(info);
    View row = ui.inflate(R.layout.view_product_fact, info);
    // Plain labels avoid repeated decorative icons and leave room for long values.
    get(row, R.id.glyph).setVisibility(View.GONE);
    text(row, R.id.label, label);
    text(row, R.id.amount, value);
    info.addView(row);
  }
}
