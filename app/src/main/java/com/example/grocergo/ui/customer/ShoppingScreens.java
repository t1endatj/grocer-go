package com.example.grocergo.ui.customer;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.model.MarketData;
import com.example.grocergo.ui.common.MarketViews;
import java.util.ArrayList;
import java.util.List;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;
import static com.example.grocergo.util.Formatters.*;

public final class ShoppingScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;

    public ShoppingScreens(MainActivity app) { this.app = app; ui = app.ui; data = app.data; }

    public void welcome() {
        String[] titles = {"Tươi từ chợ,\ngiao tận bếp", "Chọn đúng thứ\nbạn cần", "Từng món,\nđều rõ ràng"};
        String[] captions = {"Chọn thực phẩm theo món và nhận chung trong một chuyến.",
            "Đặt theo cân, chọn cách sơ chế và hẹn giờ nhận hàng.",
            "Theo dõi sạp chuẩn bị món và xem tổng sau cân."};
        int[] photos = {R.drawable.market_trolley, R.drawable.market_tomato, R.drawable.market_avocado};
        int step = app.introStep;
        text(app.screen, R.id.intro_title, titles[step]);
        text(app.screen, R.id.intro_note, captions[step]);
        text(app.screen, R.id.intro_index, (step == 0 ? "●" : "○") + "   " + (step == 1 ? "●" : "○") + "   " + (step == 2 ? "●" : "○"));
        get(app.screen, R.id.skip_intro).setOnClickListener(v -> app.endIntro());
        MarketViews.<ImageView>get(app.screen, R.id.intro_photo).setImageResource(photos[step]);
        if (step == 0) {
            MarketViews.<TextView>get(app.screen, R.id.intro_title).setTextColor(Color.WHITE);
            for (int id : new int[]{R.id.intro_index, R.id.intro_note, R.id.skip_intro})
                MarketViews.<TextView>get(app.screen, id).setTextColor(0xffe3eee4);
        }
        text(app.screen, R.id.intro_continue, step == 2 ? "Bắt đầu đi chợ" : "Tiếp tục");
        get(app.screen, R.id.intro_continue).setOnClickListener(v -> {
            if (app.introStep < 2) { app.introStep++; app.render(0); } else app.endIntro();
        });
    }

    public void shop() {
        text(app.screen, R.id.shop_street, data.address().street);
        get(app.screen, R.id.shop_pin).setOnClickListener(v -> app.addresses());
        get(app.screen, R.id.shop_address).setOnClickListener(v -> app.addresses());
        get(app.screen, R.id.shop_order_updates).setOnClickListener(v -> app.orders());
        visible(get(app.screen, R.id.saved_title), app.onlySaved);

        EditText search = get(app.screen, R.id.search);
        search.setSaveEnabled(false);
        if (app.onlySaved) search.setHint("Tìm trong món đã lưu…");
        search.setText(app.query);
        search.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            dismissSearch(search);
            return true;
        });
        ui.watch(search, value -> { app.query = value; drawProducts(false); });
        get(app.screen, R.id.search_filter).setOnClickListener(v ->
            ui.pick("Danh mục", DEPARTMENTS, app.department, this::selectDepartment));
        get(app.screen, R.id.department_chip).setOnClickListener(v -> selectDepartment(0));
        get(app.screen, R.id.query_chip).setOnClickListener(v -> {
            if (search.hasFocus()) dismissSearch(search);
            search.setText("");
        });
        get(app.screen, R.id.banner_action).setOnClickListener(v -> selectDepartment(1));
        drawCategories();
        drawProducts(true);
    }

    private void dismissSearch(EditText search) {
        ((InputMethodManager) app.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    private void selectDepartment(int department) {
        app.department = department;
        app.expanded = false;
        drawCategories();
        drawProducts(true);
    }

    private void drawCategories() {
        LinearLayout row = app.slot(R.id.categories);
        row.removeAllViews();
        int[] photos = {R.drawable.market_basket, R.drawable.market_tomato, R.drawable.market_fish, R.drawable.market_rice};
        int[] tints = {0xfff2dcea, 0xffdcebef, 0xfff3e4cb, 0xffe9edd2};
        for (int i = 0; i < DEPARTMENTS.length; i++) {
            int selected = i;
            View item = ui.inflate(R.layout.view_category, row);
            ImageView photo = get(item, R.id.photo);
            photo.setImageResource(photos[i]);
            int border = app.department == i && i != 0 ? ui.color(R.color.forest) : Color.WHITE;
            ui.colorPlate(photo, tints[i], border, 19);
            text(item, R.id.label, DEPARTMENTS[i]);
            item.setSelected(app.department == i);
            row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            item.setOnClickListener(v -> selectDepartment(selected));
        }
    }

    private void drawProducts(boolean animateResults) {
        View results = get(app.screen, R.id.shop_results);
        results.animate().cancel();
        results.setAlpha(1f);
        results.setTranslationY(0f);

        String query = searchKey(app.query.trim());
        boolean home = query.isEmpty() && app.department == 0 && !app.onlySaved;
        boolean shelf = home && !app.expanded;
        List<Product> catalog = shopCatalog();
        List<Product> products = filterProducts(catalog, query);
        boolean showFilters = !app.onlySaved || !catalog.isEmpty();

        bindShopHeading(query, home, shelf);
        bindShopFilters(showFilters, !query.isEmpty());
        showProductResults(products, shelf, showFilters);
        if (animateResults) {
            results.setAlpha(.8f);
            results.setTranslationY(ui.dp(5));
            results.animate().alpha(1f).translationY(0f).setDuration(180L).start();
        }
    }

    private List<Product> shopCatalog() {
        if (!app.onlySaved) return CATALOG;
        List<Product> saved = new ArrayList<>();
        for (Product product : CATALOG) {
            if (data.favorites.contains(product.id)) saved.add(product);
        }
        return saved;
    }

    private List<Product> filterProducts(List<Product> catalog, String query) {
        List<Product> matches = new ArrayList<>();
        for (Product product : catalog) {
            if ((app.department == 0 || product.department == app.department)
                && searchKey(product.name).contains(query)) matches.add(product);
        }
        return matches;
    }

    private void bindShopHeading(String query, boolean home, boolean shelf) {
        LinearLayout heading = app.slot(R.id.shelf_heading);
        heading.removeAllViews();
        visible(get(app.screen, R.id.banner), shelf);
        if (!app.onlySaved) {
            String title = !query.isEmpty() ? "Kết quả tìm kiếm" : app.department != 0 ?
                DEPARTMENTS[app.department] : app.expanded ? "Tất cả món" : "Từ chợ gần bạn";
            ui.heading(heading, title, app.expanded ? "Thu gọn" : "Xem tất cả", home ? () -> {
                app.expanded = !app.expanded; drawProducts(true);
            } : null);
        }
        visible(get(app.screen, R.id.shelf_scroll), shelf);
    }

    private void bindShopFilters(boolean showFilters, boolean hasQuery) {
        EditText search = get(app.screen, R.id.search);
        if (!showFilters && search.hasFocus()) dismissSearch(search);
        visible(get(app.screen, R.id.categories), showFilters);
        visible(get(app.screen, R.id.shop_search_bar), showFilters);
        updateFilterChips(showFilters, hasQuery);
    }

    private void showProductResults(List<Product> products, boolean shelf, boolean showFilters) {
        LinearLayout items = app.slot(R.id.items), strip = app.slot(R.id.shelf);
        items.removeAllViews();
        strip.removeAllViews();
        items.setPadding(0, app.onlySaved && !products.isEmpty() ? ui.dp(16) : 0, 0, 0);
        if (products.isEmpty()) {
            if (showFilters) {
                emptyState(items, R.drawable.ic_search, "Không có món phù hợp",
                    "Thử đổi từ khóa hoặc chọn danh mục khác.", "Xóa bộ lọc", () -> app.shop(app.onlySaved));
            } else {
                emptyState(items, R.drawable.ic_heart, "Bạn chưa lưu món nào",
                    "Chạm vào trái tim trên món bạn thích để dễ tìm lại.", "Khám phá món", () -> app.shop(false));
            }
        } else if (shelf) {
            for (Product product : products) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(146), ViewGroup.LayoutParams.WRAP_CONTENT);
                p.rightMargin = ui.dp(9);
                strip.addView(productTile(strip, product), p);
            }
        } else {
            showProductGrid(items, products);
        }
    }

    private void showProductGrid(LinearLayout items, List<Product> products) {
        LinearLayout row = null;
        for (int i = 0; i < products.size(); i++) {
            if (i % 2 == 0) row = ui.row(items, 9);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i % 2 == 0) p.rightMargin = ui.dp(8);
            row.addView(productTile(row, products.get(i)), p);
        }
        if (products.size() % 2 == 1 && row != null) row.addView(new View(app), new LinearLayout.LayoutParams(0, 1, 1));
    }

    private void updateFilterChips(boolean showFilters, boolean hasQuery) {
        TextView department = get(app.screen, R.id.department_chip);
        TextView query = get(app.screen, R.id.query_chip);
        boolean hasDepartment = app.department != 0;
        visible(get(app.screen, R.id.active_filter_bar), showFilters && (hasDepartment || hasQuery));
        visible(department, hasDepartment);
        visible(query, hasQuery);
        if (hasDepartment) {
            String name = DEPARTMENTS[app.department];
            department.setText(name);
            department.setContentDescription("Bỏ lọc danh mục " + name);
        }
        if (hasQuery) {
            String keyword = app.query.trim();
            query.setText(keyword);
            query.setContentDescription("Xóa từ khóa " + keyword);
        }
    }

    private void emptyState(LinearLayout target, int image, String title, String note, String action, Runnable onClick) {
        View state = ui.inflate(R.layout.view_empty_state, target);
        MarketViews.<ImageView>get(state, R.id.photo).setImageResource(image);
        text(state, R.id.label, title);
        text(state, R.id.note, note);
        text(state, R.id.action, action);
        get(state, R.id.action).setOnClickListener(v -> onClick.run());
        target.addView(state);
    }

    private View productTile(LinearLayout parent, Product item) {
        View tile = ui.inflate(R.layout.view_product, parent);
        MarketViews.<ImageView>get(tile, R.id.photo).setImageResource(item.image);
        text(tile, R.id.label, item.name);
        text(tile, R.id.note, "Mỗi " + weight(item.grams));
        text(tile, R.id.amount, money(item.price));
        ImageButton heart = get(tile, R.id.heart);
        setHeart(heart, item);
        heart.setOnClickListener(v -> {
            app.toggleFavorite(item.id); setHeart(heart, item);
            if (app.onlySaved) drawProducts(false);
        });
        View add = get(tile, R.id.add);
        add.setContentDescription(item.preparation.length > 1 ? "Chọn khối lượng và cách sơ chế cho " + item.name :
            "Thêm " + weight(item.grams) + " " + item.name + " vào giỏ");
        add.setOnClickListener(v -> {
            if (item.preparation.length > 1) quickAdd(item);
            else if (app.add(item.id, 0, 1)) app.updateCustomerTabs();
        });
        tile.setOnClickListener(v -> app.detail(item.id));
        return tile;
    }

    private void quickAdd(Product item) {
        EditText search = get(app.screen, R.id.search);
        if (search.hasFocus()) dismissSearch(search);
        View panel = ui.inflate(R.layout.view_quick_add, null);
        text(panel, R.id.label, item.name);
        text(panel, R.id.note, money(item.price) + " / " + weight(item.grams));
        MarketViews.<ImageView>get(panel, R.id.photo).setImageResource(item.image);

        RadioGroup preparation = get(panel, R.id.quick_preparation);
        for (int i = 0; i < item.preparation.length; i++) {
            RadioButton option = new RadioButton(app);
            option.setId(View.generateViewId());
            option.setTag(i);
            option.setText(preparationLabel(item, i));
            option.setTextSize(14);
            option.setMinHeight(ui.dp(48));
            preparation.addView(option, new RadioGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        preparation.check(preparation.getChildAt(0).getId());
        int[] prep = {0}, quantity = {1};
        View less = get(panel, R.id.quick_less), more = get(panel, R.id.quick_more);
        less.setContentDescription("Giảm " + weight(item.grams));
        more.setContentDescription("Tăng " + weight(item.grams));
        Button add = get(panel, R.id.quick_add);
        Runnable update = () -> {
            int room = data.cartRoom(item.id, prep[0]);
            quantity[0] = Math.max(1, Math.min(quantity[0], room));
            Line choice = new Line(item.id, prep[0], quantity[0]);
            text(panel, R.id.quick_weight, weight(choice.grams()));
            text(panel, R.id.quick_hint, room == 0 ? "Giỏ đã đủ số lượng cho cách sơ chế này." :
                "Phí sơ chế cho phần đã chọn: " + money(choice.prepFee()));
            less.setEnabled(quantity[0] > 1);
            less.setAlpha(less.isEnabled() ? 1f : .45f);
            more.setEnabled(quantity[0] < room);
            more.setAlpha(more.isEnabled() ? 1f : .45f);
            add.setEnabled(room > 0);
            add.setText(room > 0 ? "Thêm vào giỏ · " + money(choice.price()) : "Đã đạt giới hạn");
        };
        less.setOnClickListener(v -> { quantity[0]--; update.run(); });
        more.setOnClickListener(v -> { quantity[0]++; update.run(); });
        preparation.setOnCheckedChangeListener((group, id) -> {
            View option = group.findViewById(id);
            if (option == null) return;
            prep[0] = (Integer) option.getTag();
            update.run();
        });
        update.run();
        Dialog dialog = ui.showBottomSheet(panel, "Thêm " + item.name + " vào giỏ");
        get(panel, R.id.quick_close).setOnClickListener(v -> dialog.dismiss());
        add.setOnClickListener(v -> {
            if (app.add(item.id, prep[0], quantity[0])) {
                dialog.dismiss();
                app.updateCustomerTabs();
            } else update.run();
        });
    }

    private String preparationLabel(Product item, int option) {
        return item.preparation[option] + (item.fee[option] > 0 ? " +" + money(item.fee[option]) : "");
    }

    private void setHeart(ImageButton heart, Product item) {
        boolean saved = data.favorites.contains(item.id);
        heart.setSelected(saved);
        heart.setBackgroundResource(saved ? R.drawable.bg_forest_pill : R.drawable.bg_light_pill);
        ui.tint(heart, saved ? Color.WHITE : ui.color(R.color.ink));
        heart.setContentDescription((saved ? "Bỏ lưu " : "Lưu ") + item.name);
    }

    public void product() {
        Product p = MarketData.product(app.productId);
        bindProductOverview(p);

        int room = data.cartRoom(p.id, app.preparation);
        app.quantity = Math.max(1, Math.min(app.quantity, room));
        Line selection = new Line(p.id, app.preparation, app.quantity);
        bindProductOptions(p, selection, room);

        LinearLayout description = ui.card(app.slot(R.id.tools));
        ui.title(description, "Mô tả"); ui.note(description, p.description);
        bindProductActions(selection, room > 0);
    }

    private void bindProductOverview(Product p) {
        MarketViews.<ImageView>get(app.screen, R.id.detail_photo).setImageResource(p.image);
        ImageButton heart = app.rightAction(R.drawable.ic_heart, "Lưu món", () -> {
            app.toggleFavorite(p.id); app.refresh();
        });
        setHeart(heart, p);
        LinearLayout heading = app.slot(R.id.hero);
        View details = ui.inflate(R.layout.view_product_heading, heading);
        text(details, R.id.label, p.name);
        text(details, R.id.note, "Bán theo " + weight(p.grams));
        text(details, R.id.amount, money(p.price));
        ui.append(heading, details, 2);
        LinearLayout facts = app.slot(R.id.items);
        ui.heading(facts, "Thông tin sản phẩm", data.pinned.contains(p.shop) ? "Bỏ ghim" : "Ghim sạp",
            () -> app.togglePin(p.shop));
        LinearLayout info = ui.card(facts);
        productFact(info, R.drawable.ic_list, "Danh mục", DEPARTMENTS[p.department]);
        productFact(info, R.drawable.ic_pin, "Xuất xứ", p.origin);
        productFact(info, R.drawable.ic_clock, "Bảo quản", p.storage);
        productFact(info, R.drawable.ic_shop, "Gian hàng", p.shop);
    }

    private void bindProductOptions(Product p, Line selection, int room) {
        LinearLayout options = ui.card(app.slot(R.id.tools));
        ui.title(options, "Số lượng");
        quantity(options, weight(selection.grams()), selection.quantity > 1, selection.quantity < room,
            () -> { app.quantity--; app.refresh(); }, () -> { app.quantity++; app.refresh(); });
        if (p.preparation.length > 1) {
            ui.title(options, "Sơ chế");
            String[] labels = new String[p.preparation.length];
            for (int i = 0; i < labels.length; i++) labels[i] = preparationLabel(p, i);
            ui.choices(options, labels, app.preparation, index -> { app.preparation = index; app.refresh(); });
        }
    }

    private void bindProductActions(Line selection, boolean canAdd) {
        View footer = app.actionFooter(R.layout.view_product_actions);
        Button add = get(footer, R.id.detail_add);
        add.setText(canAdd ? "Thêm vào giỏ · " + money(selection.price()) : "Đã đạt giới hạn");
        add.setEnabled(canAdd);
        add.setOnClickListener(v -> {
            app.add(selection.productId, selection.prep, selection.quantity);
            app.refresh();
        });
        View cart = get(footer, R.id.detail_cart);
        visible(cart, !data.cartLines().isEmpty());
        cart.setOnClickListener(v -> app.cart());
    }

    private void productFact(LinearLayout info, int icon, String label, String value) {
        View row = ui.inflate(R.layout.view_product_fact, info);
        MarketViews.<ImageView>get(row, R.id.glyph).setImageResource(icon);
        text(row, R.id.label, label);
        text(row, R.id.amount, value);
        info.addView(row);
    }

    private void quantity(LinearLayout target, String label, boolean canDecrease, boolean canIncrease, Runnable decrease, Runnable increase) {
        LinearLayout row = ui.row(target, 4);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        ImageButton less = ui.icon(row, R.drawable.ic_less, "Giảm số lượng", decrease);
        less.setEnabled(canDecrease); less.setAlpha(canDecrease ? 1f : .45f);
        row.addView(less, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        TextView value = (TextView) ui.inflate(R.layout.view_text_button, row);
        value.setText(label);
        row.addView(value);
        ImageButton plus = ui.icon(row, R.drawable.ic_add, "Tăng số lượng", increase);
        plus.setEnabled(canIncrease); plus.setAlpha(canIncrease ? 1f : .45f);
        row.addView(plus, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
    }

    public void cart() {
        LinearLayout items = app.slot(R.id.items);
        if (data.cartLines().isEmpty()) {
            items.setGravity(Gravity.CENTER);
            emptyState(items, R.drawable.market_basket, "Giỏ hàng đang trống",
                "Chọn món bạn cần rồi thêm vào giỏ.", "Đi chợ", () -> app.shop(false));
            return;
        }
        for (Line line : data.cartLines()) {
            LinearLayout card = ui.card(items);
            ui.food(card, line, 0);
            quantity(card, weight(line.grams()), line.quantity > 1, line.quantity < Line.MAX_QUANTITY,
                () -> updateCartQuantity(line, line.quantity - 1), () -> updateCartQuantity(line, line.quantity + 1));
            LinearLayout row = ui.row(card, 0);
            ui.smallAction(row, "Xóa món", () -> {
                if (data.removeCartLine(line)) app.refresh();
            });
        }
        Quote quote = data.cartQuote();
        LinearLayout summary = ui.card(app.slot(R.id.totals));
        ui.price(summary, "Tiền món", quote.goods, false);
        if (quote.prep > 0) ui.price(summary, "Phí sơ chế", quote.prep, false);
        ui.divider(summary);
        ui.price(summary, "Tiền hàng tạm tính", quote.goods + quote.prep, true);
        ui.button(summary, "Tiếp tục đặt đơn", () -> app.navigate(CHECKOUT));
    }

    private void updateCartQuantity(Line line, int quantity) {
        if (data.setCartQuantity(line, quantity)) app.refresh();
    }

    public void checkout() {
        LinearLayout delivery = ui.card(app.slot(R.id.delivery));
        ui.title(delivery, "Nhận hàng");
        String[] addresses = new String[data.addresses.size()];
        for (int i = 0; i < addresses.length; i++) addresses[i] = data.addresses.get(i).name + " · " + data.addresses.get(i).street;
        ui.link(delivery, "Địa chỉ giao", addresses[data.address], R.drawable.ic_pin, () -> ui.pick("Địa chỉ giao", addresses, data.address,
            index -> { data.address = index; app.changed(); }));
        ui.link(delivery, "Khung giờ giao", "Ngày mai · " + SLOTS[data.slot], R.drawable.ic_clock, () -> ui.pick("Ngày mai", SLOTS, data.slot,
            index -> { data.slot = index; app.changed(); }));
        LinearLayout policy = ui.card(app.slot(R.id.policy));
        ui.title(policy, "Nếu sạp hết hàng");
        ui.choices(policy, STOCK, data.stock, index -> { data.stock = index; app.changed(); });
        ui.note(policy, data.stock == 0 ?
            "Tự động chuyển sang sạp khác cho cùng món và cách sơ chế. Nếu hết sạp thay thế, món sẽ được bỏ." :
            "Chỉ giao các món còn hàng. Nếu hết tất cả món, đơn sẽ hủy.");
        LinearLayout items = ui.card(app.slot(R.id.items));
        ui.title(items, "Món đã chọn");
        for (Line line : data.cartLines()) ui.food(items, line, 0);
        Quote q = data.cartQuote();
        LinearLayout totals = ui.card(app.slot(R.id.totals));
        ui.title(totals, "Thanh toán");
        ui.link(totals, PAYMENT[data.payment], "Đổi phương thức thanh toán mẫu", R.drawable.ic_card, app::wallet);
        ui.price(totals, "Tiền món", q.goods, false);
        if (q.prep > 0) ui.price(totals, "Phí sơ chế", q.prep, false);
        ui.price(totals, "Phí giao · " + q.route(), q.delivery, false);
        ui.divider(totals);
        ui.note(totals, "Tạm giữ gồm tổng ước tính và " + money(q.hold() - q.total()) +
            " dự phòng. Phần dư được giải phóng sau khi đối chiếu số cân.");
        LinearLayout footer = app.actionFooter();
        ui.price(footer, "Tổng ước tính", q.total(), true);
        ui.price(footer, "Khoản tạm giữ mẫu", q.hold(), false);
        ui.note(footer, "Đơn mẫu không thu tiền.");
        ui.button(footer, "Đặt đơn mẫu", app::placeOrder).setEnabled(!data.cartLines().isEmpty());
    }
}
