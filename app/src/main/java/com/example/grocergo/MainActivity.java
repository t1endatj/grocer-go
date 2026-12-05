package com.example.grocergo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.model.MarketData.Line;
import com.example.grocergo.model.MarketData.Order;
import com.example.grocergo.ui.admin.AdminScreens;
import com.example.grocergo.ui.auth.AuthScreens;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.TabDock;
import com.example.grocergo.ui.customer.CustomerScreens;
import com.example.grocergo.ui.customer.ShoppingScreens;
import com.example.grocergo.ui.driver.DriverScreens;
import com.example.grocergo.ui.seller.SellerScreens;
import static com.example.grocergo.model.MarketData.product;
import static com.example.grocergo.ui.common.MarketViews.get;

public final class MainActivity extends Activity {
    public static final String SAMPLE_OTP = "123456";

    public enum Page {
        WELCOME(R.layout.screen_welcome, ""),
        SHOP(R.layout.screen_shop, ""), PRODUCT(R.layout.screen_product, "Chi tiết món"),
        CART(R.layout.screen_cart, "Giỏ hàng"), CHECKOUT(R.layout.screen_checkout, "Xác nhận đặt đơn"),
        TRACKING(R.layout.screen_tracking, "Theo dõi đơn"), ORDERS(R.layout.screen_orders, "Đơn hàng"),
        INCIDENT(R.layout.screen_hero_items, "Xử lý sự cố"), RECEIPT(R.layout.screen_receipt, "Biên nhận"),
        ACCOUNT(R.layout.screen_account, "Tài khoản"), ADDRESSES(R.layout.screen_addresses, "Địa chỉ giao hàng"),
        WALLET(R.layout.screen_hero_items, "Ví và thanh toán"), COMPLAINT(R.layout.screen_hero_items, "Khiếu nại"),
        REVIEW(R.layout.screen_hero_items, "Đánh giá"), LOGIN(R.layout.screen_hero_items, "Đăng nhập"),
        OTP(R.layout.screen_hero_items, "Xác thực OTP"),
        SELLER(R.layout.screen_hero_items_tools, "Đơn con của gian hàng"), SELLER_DETAIL(R.layout.screen_hero_items_tools, "Chi tiết đơn con"),
        SELLER_WEIGH(R.layout.screen_hero_tools_items, "Cân hàng và ảnh cân"),
        SELLER_PROFILE(R.layout.screen_hero_items, "Hồ sơ gian hàng"), SELLER_CATALOG(R.layout.screen_seller_catalog, "Danh mục và tồn kho"),
        SELLER_EDIT(R.layout.screen_hero_items, "Mặt hàng"), SELLER_EARNINGS(R.layout.screen_hero_items, "Tiền hàng và chi trả"),
        DRIVER(R.layout.screen_hero_items_tools, "Nhận chuyến"), DRIVER_ROUTE(R.layout.screen_hero_tools_items, "Tuyến giao"),
        DRIVER_HANDOFF(R.layout.screen_hero_items, "Bàn giao"), DRIVER_INCIDENT(R.layout.screen_hero_items, "Báo sự cố"),
        DRIVER_PROFILE(R.layout.screen_hero_items, "Hồ sơ tài xế"), DRIVER_HISTORY(R.layout.screen_hero_items, "Lịch sử và thu nhập"),
        ADMIN_ORDERS(R.layout.screen_hero_tools_items, "Quản trị viên"),
        ADMIN_PARTNERS(R.layout.screen_hero_tools_items, "Duyệt đối tác"),
        ADMIN_AREAS(R.layout.screen_hero_tools_items, "Khu vực và khung giờ"),
        ADMIN_RULES(R.layout.screen_hero_items, "Phí giao và phân đơn"),
        ADMIN_ALERTS(R.layout.screen_hero_tools_items, "Cảnh báo vận hành"),
        ADMIN_COMPLAINTS(R.layout.screen_hero_items, "Khiếu nại và hoàn tiền"),
        ADMIN_PAYOUTS(R.layout.screen_hero_items, "Đối soát và chi trả");
        public final int layout;
        public final String title;
        Page(int layout, String title) { this.layout = layout; this.title = title; }
        public boolean seller() { return ordinal() >= SELLER.ordinal() && ordinal() <= SELLER_EARNINGS.ordinal(); }
        public boolean driver() { return ordinal() >= DRIVER.ordinal() && ordinal() <= DRIVER_HISTORY.ordinal(); }
        public boolean admin() { return ordinal() >= ADMIN_ORDERS.ordinal(); }
        public boolean orderPage() { return this == TRACKING || this == INCIDENT || this == RECEIPT || this == COMPLAINT || this == REVIEW; }
    }

    public DemoStore data;
    public MarketViews ui;
    public View screen;
    public Page page;
    private Page cartBack = Page.SHOP, ordersBack = Page.SHOP, walletBack = Page.ACCOUNT, introBack = Page.SHOP, addressBack = Page.ACCOUNT;
    public int productId = 1, quantity = 1, preparation, department, introStep, orderId, stopIndex, orderFilter;
    public int editingAddress = -2, editingListing = -1;
    public String query = "", otpPhone = "";
    public boolean onlySaved, expanded;
    private SharedPreferences preferences;
    private View root;
    private FrameLayout host, headerLeft, headerRight;
    private LinearLayout header, footer;
    private TextView headerTitle;
    private AuthScreens auth;
    private ShoppingScreens shopping;
    private CustomerScreens customer;
    private SellerScreens seller;
    private DriverScreens driver;
    private AdminScreens admin;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("grocergo_demo", MODE_PRIVATE);
        data = new DemoStore(preferences);
        page = data.isAdmin() ? Page.ADMIN_ORDERS : preferences.getBoolean("intro_seen", false) ? Page.SHOP : Page.WELCOME;
        orderId = data.orders.get(0).number;
        if (state != null) {
            page = Page.valueOf(state.getString("page", page.name()));
            productId = state.getInt("product", 1); quantity = state.getInt("quantity", 1); preparation = state.getInt("prep");
            orderId = state.getInt("order", orderId); stopIndex = state.getInt("stop");
            orderFilter = state.getInt("orderFilter");
            introStep = state.getInt("intro"); department = state.getInt("department");
            editingAddress = state.getInt("address", -2); editingListing = state.getInt("listing", -1);
            onlySaved = state.getBoolean("onlySaved"); expanded = state.getBoolean("expanded");
            query = state.getString("query", ""); otpPhone = state.getString("otpPhone", "");
            cartBack = Page.valueOf(state.getString("cartBack", cartBack.name()));
            ordersBack = Page.valueOf(state.getString("ordersBack", ordersBack.name()));
            walletBack = Page.valueOf(state.getString("walletBack", walletBack.name()));
            introBack = Page.valueOf(state.getString("introBack", introBack.name()));
            addressBack = Page.valueOf(state.getString("addressBack", addressBack.name()));
        }
        setContentView(R.layout.activity_main);
        root = findViewById(R.id.app_root);
        root.setSaveFromParentEnabled(false);
        prepareInsets(root);
        ui = new MarketViews(this);
        host = findViewById(R.id.screen_host);
        footer = findViewById(R.id.app_footer);
        header = findViewById(R.id.app_header);
        headerLeft = findViewById(R.id.header_left);
        headerRight = findViewById(R.id.header_right);
        headerTitle = findViewById(R.id.header_title);
        auth = new AuthScreens(this);
        shopping = new ShoppingScreens(this);
        customer = new CustomerScreens(this);
        seller = new SellerScreens(this);
        driver = new DriverScreens(this);
        admin = new AdminScreens(this);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
        render(0);
    }

    private void prepareInsets(View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, Math.max(safe.bottom, keyboard.bottom));
                return insets;
            });
            root.requestApplyInsets();
        }
    }

    private void pageColors(boolean dark) {
        boolean shop = page == Page.SHOP;
        root.setBackgroundResource(dark ? R.drawable.bg_welcome : shop ? R.drawable.bg_shop_page : R.drawable.bg_page);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : light, light);
        } else {
            getWindow().setStatusBarColor(dark ? 0xff182f23 : shop ? getColor(R.color.shop_sage) : 0xffadc3b1);
            getWindow().setNavigationBarColor(dark ? 0xff3b5947 : Build.VERSION.SDK_INT >= 26 ? 0xffe4ede4 : 0xff173e25);
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
            getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : light);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page", page.name());
        state.putInt("product", productId); state.putInt("quantity", quantity); state.putInt("prep", preparation);
        state.putInt("order", orderId); state.putInt("stop", stopIndex);
        state.putInt("orderFilter", orderFilter);
        state.putInt("intro", introStep); state.putInt("department", department);
        state.putInt("address", editingAddress); state.putInt("listing", editingListing);
        state.putBoolean("onlySaved", onlySaved); state.putBoolean("expanded", expanded);
        state.putString("query", query); state.putString("otpPhone", otpPhone);
        state.putString("cartBack", cartBack.name()); state.putString("ordersBack", ordersBack.name());
        state.putString("walletBack", walletBack.name()); state.putString("introBack", introBack.name());
        state.putString("addressBack", addressBack.name());
    }

    public void render(int scrollY) {
        if (page.admin() && !data.isAdmin()) {
            otpPhone = AdminStore.SAMPLE_PHONE;
            page = Page.LOGIN;
        }
        pageColors(page == Page.WELCOME && introStep == 0);
        TabDock previousDock = get(footer, R.id.tab_dock);
        installScreen();
        bindHeader();
        renderPage();
        bindTabs(previousDock);
        ScrollView scroll = screen.findViewById(R.id.page_scroll);
        if (scrollY > 0 && scroll != null) scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private void installScreen() {
        host.removeAllViews();
        footer.removeAllViews();
        headerLeft.removeAllViews();
        headerRight.removeAllViews();
        screen = ui.inflate(page.layout, host);
        host.addView(screen);
    }

    private void bindHeader() {
        boolean showHeader = page != Page.SHOP && page != Page.WELCOME;
        MarketViews.visible(header, showHeader);
        if (showHeader) {
            headerTitle.setText(page.title);
            ui.header(headerLeft, R.drawable.ic_back, "Quay lại", this::back);
        }
    }

    private void renderPage() {
        switch (page) {
            case WELCOME: shopping.welcome(); break;
            case SHOP: shopping.shop(); break;
            case PRODUCT: shopping.product(); break;
            case CART: shopping.cart(); break;
            case CHECKOUT: shopping.checkout(); break;
            case ORDERS: customer.orders(); break;
            case TRACKING: customer.tracking(); break;
            case INCIDENT: customer.incident(); break;
            case RECEIPT: customer.receipt(); break;
            case ACCOUNT: customer.account(); break;
            case ADDRESSES: customer.addresses(); break;
            case WALLET: customer.wallet(); break;
            case COMPLAINT: customer.complaint(); break;
            case REVIEW: customer.review(); break;
            case LOGIN: auth.login(); break;
            case OTP: auth.otp(); break;
            case SELLER: seller.seller(); break;
            case SELLER_DETAIL: seller.sellerDetail(false); break;
            case SELLER_WEIGH: seller.sellerDetail(true); break;
            case SELLER_PROFILE: seller.profile(); break;
            case SELLER_CATALOG: seller.catalog(); break;
            case SELLER_EDIT: seller.editListing(); break;
            case SELLER_EARNINGS: seller.earnings(); break;
            case DRIVER: driver.driver(); break;
            case DRIVER_ROUTE: driver.route(); break;
            case DRIVER_HANDOFF: driver.handoff(); break;
            case DRIVER_INCIDENT: driver.driverIncident(); break;
            case DRIVER_PROFILE: driver.profile(); break;
            case DRIVER_HISTORY: driver.history(); break;
            case ADMIN_ORDERS: admin.orders(); break;
            case ADMIN_PARTNERS: admin.partners(); break;
            case ADMIN_AREAS: admin.areas(); break;
            case ADMIN_RULES: admin.rules(); break;
            case ADMIN_ALERTS: admin.alerts(); break;
            case ADMIN_COMPLAINTS: admin.complaints(); break;
            case ADMIN_PAYOUTS: admin.payouts(); break;
        }
    }

    private void bindTabs(TabDock previousDock) {
        if (page == Page.SHOP || page == Page.CART || page == Page.ACCOUNT) customerTabs().slideFrom(previousDock);
        if (page.seller() || page.driver() || page.orderPage()) roleTabs().slideFrom(previousDock);
    }

    public void refresh() {
        ScrollView scroll = screen.findViewById(R.id.page_scroll);
        render(scroll == null ? 0 : scroll.getScrollY());
    }
    public void changed() { data.save(); refresh(); }
    public void navigate(Page target) {
        View focus = getCurrentFocus();
        if (focus != null) {
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
        page = target;
        render(0);
    }
    public LinearLayout slot(int viewId) { return get(screen, viewId); }
    public Order order() { return data.order(orderId); }
    public void openOrder(int id, Page target) { orderId = id; stopIndex = 0; navigate(target); }
    public void shop(boolean saved) { onlySaved = saved; department = 0; expanded = false; query = ""; navigate(Page.SHOP); }
    public void cart() { if (page != Page.CART) { cartBack = page; navigate(Page.CART); } }
    public void orders() { ordersBack = page; navigate(Page.ORDERS); }
    public void wallet() { walletBack = page; navigate(Page.WALLET); }
    public void addresses() { addressBack = page; editingAddress = -2; navigate(Page.ADDRESSES); }
    public void detail(int id) { productId = id; quantity = 1; preparation = 0; navigate(Page.PRODUCT); }
    public void startIntro() { introBack = Page.ACCOUNT; introStep = 0; navigate(Page.WELCOME); }
    public void endIntro() { preferences.edit().putBoolean("intro_seen", true).apply(); navigate(introBack); }
    public void customerLogin() { otpPhone = data.phone; navigate(Page.LOGIN); }
    public void adminLogin() { otpPhone = AdminStore.SAMPLE_PHONE; navigate(Page.LOGIN); }
    public void finishLogin(String code) {
        if (page != Page.OTP || !SAMPLE_OTP.equals(code) || !otpPhone.matches("0[0-9]{9}")) return;
        data.phone = otpPhone;
        data.save();
        navigate(data.isAdmin() ? Page.ADMIN_ORDERS : Page.ACCOUNT);
    }
    public void logout() {
        data.phone = "";
        otpPhone = "";
        data.save();
        navigate(Page.ACCOUNT);
    }
    public boolean add(int id, int prep, int n) {
        boolean added = data.add(id, prep, n);
        Toast.makeText(this, added ? "Đã thêm " + product(id).name + " vào giỏ" : "Đã đạt số lượng tối đa", Toast.LENGTH_SHORT).show();
        return added;
    }
    public void toggleFavorite(int id) { if (!data.favorites.add(id)) data.favorites.remove(id); data.save(); }
    public void togglePin(String shop) { if (!data.pinned.add(shop)) data.pinned.remove(shop); changed(); }
    public void placeOrder() {
        if (data.cartLines().isEmpty()) return;
        Order order = data.placeOrder();
        orderFilter = 0;
        ordersBack = Page.SHOP;
        openOrder(order.number, Page.TRACKING);
    }
    public LinearLayout actionFooter() {
        return (LinearLayout) actionFooter(R.layout.view_footer);
    }
    public View actionFooter(int layout) {
        View content = ui.inflate(layout, footer);
        footer.addView(content);
        return content;
    }
    public ImageButton rightAction(int icon, String label, Runnable callback) { return ui.header(headerRight, icon, label, callback); }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() { back(); }
    public void back() {
        switch (page) {
            case WELCOME: endIntro(); break;
            case SHOP: if (onlySaved || expanded || !query.isEmpty() || department != 0) shop(false); else finish(); break;
            case PRODUCT: case ACCOUNT: navigate(Page.SHOP); break;
            case CART: navigate(cartBack); break;
            case CHECKOUT: navigate(Page.CART); break;
            case ORDERS: navigate(ordersBack); break;
            case TRACKING: navigate(Page.ORDERS); break;
            case LOGIN: navigate(Page.ACCOUNT); break;
            case ADDRESSES: navigate(addressBack); break;
            case OTP: navigate(Page.LOGIN); break;
            case WALLET: navigate(walletBack); break;
            case INCIDENT: case RECEIPT: case COMPLAINT: case REVIEW: case SELLER: case DRIVER: navigate(Page.TRACKING); break;
            case SELLER_DETAIL: case SELLER_PROFILE: case SELLER_CATALOG: case SELLER_EARNINGS: navigate(Page.SELLER); break;
            case SELLER_WEIGH: navigate(Page.SELLER_DETAIL); break;
            case SELLER_EDIT: navigate(Page.SELLER_CATALOG); break;
            case DRIVER_ROUTE: case DRIVER_PROFILE: case DRIVER_HISTORY: navigate(Page.DRIVER); break;
            case DRIVER_HANDOFF: case DRIVER_INCIDENT: navigate(Page.DRIVER_ROUTE); break;
            case ADMIN_ORDERS: navigate(Page.ACCOUNT); break;
            case ADMIN_PARTNERS: case ADMIN_AREAS: case ADMIN_RULES: case ADMIN_ALERTS:
            case ADMIN_COMPLAINTS: case ADMIN_PAYOUTS: navigate(Page.ADMIN_ORDERS); break;
        }
    }

    private TabDock customerTabs() {
        TabDock dock = dock();
        dock.addTab("Đi chợ", R.drawable.ic_home, page == Page.SHOP && !onlySaved, () -> shop(false));
        dock.addTab("Đã lưu", R.drawable.ic_heart, page == Page.SHOP && onlySaved, () -> shop(true));
        int count = 0;
        for (Line line : data.cartLines()) count += line.quantity;
        dock.addTab(count == 0 ? "Giỏ hàng" : "Giỏ (" + count + ")", R.drawable.ic_cart, page == Page.CART, this::cart);
        dock.addTab("Tài khoản", R.drawable.ic_user, page == Page.ACCOUNT, () -> navigate(Page.ACCOUNT));
        return dock;
    }
    public void updateCustomerTabs() {
        TabDock previousDock = get(footer, R.id.tab_dock);
        footer.removeAllViews();
        customerTabs().slideFrom(previousDock);
    }
    private TabDock roleTabs() {
        TabDock dock = dock();
        dock.addTab("Khách hàng", R.drawable.ic_order, page.orderPage(), () -> navigate(Page.TRACKING));
        dock.addTab("Gian hàng", R.drawable.ic_shop, page.seller(), () -> navigate(Page.SELLER));
        dock.addTab("Tài xế", R.drawable.ic_truck, page.driver(), () -> navigate(Page.DRIVER));
        return dock;
    }
    private TabDock dock() {
        TabDock dock = (TabDock) ui.inflate(R.layout.view_dock, footer);
        footer.addView(dock);
        return dock;
    }
}
