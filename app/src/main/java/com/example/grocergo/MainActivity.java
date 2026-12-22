package com.example.grocergo;

import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.get;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.service.ImageUploadService;
import com.example.grocergo.ui.admin.AdminScreens;
import com.example.grocergo.ui.auth.AuthScreens;
import com.example.grocergo.ui.auth.RegistrationScreen;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotoPicker;
import com.example.grocergo.ui.common.TabDock;
import com.example.grocergo.ui.customer.AccountScreens;
import com.example.grocergo.ui.customer.CartScreen;
import com.example.grocergo.ui.customer.MealSuggestions;
import com.example.grocergo.ui.customer.OrderScreens;
import com.example.grocergo.ui.customer.ShopScreen;
import com.example.grocergo.ui.customer.WelcomeScreen;
import com.example.grocergo.ui.driver.DriverScreens;
import com.example.grocergo.ui.seller.SellerScreens;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// điều phối màn hình và giữ trạng thái điều hướng của ứng dụng
public final class MainActivity extends Activity {
  public enum Page {
    SPLASH(R.layout.screen_splash, ""),
    WELCOME(R.layout.screen_welcome, ""),
    SHOP(R.layout.screen_shop, ""),
    PRODUCT(R.layout.screen_product, "Chi tiết món"),
    CART(R.layout.screen_cart, "Giỏ hàng"),
    CHECKOUT(R.layout.screen_checkout, "Xác nhận đặt đơn"),
    TRACKING(R.layout.screen_tracking, "Theo dõi đơn"),
    ORDERS(R.layout.screen_orders, "Đơn hàng"),
    RECEIPT(R.layout.screen_receipt, "Biên nhận"),
    ACCOUNT(R.layout.screen_account, "Tài khoản"),
    PROFILE(R.layout.screen_hero_items, "Chỉnh sửa hồ sơ"),
    ADDRESSES(R.layout.screen_addresses, "Địa chỉ giao hàng"),
    WALLET(R.layout.screen_wallet, "Ví và thanh toán"),
    COMPLAINT(R.layout.screen_hero_items, "Khiếu nại"),
    REVIEW(R.layout.screen_hero_items, "Đánh giá"),
    LOGIN(R.layout.screen_hero_items, "Đăng nhập"),
    OTP(R.layout.screen_hero_items, "Xác thực OTP"),
    REGISTER(R.layout.screen_hero_items, "Đăng ký"),
    APPROVAL(R.layout.screen_hero_items, "Trạng thái hồ sơ"),
    SELLER(R.layout.screen_hero_items_tools, "Đơn con của gian hàng"),
    SELLER_DETAIL(R.layout.screen_hero_items_tools, "Chi tiết đơn con"),
    SELLER_WEIGH(R.layout.screen_hero_tools_items, "Cân hàng và ảnh cân"),
    SELLER_PROFILE(R.layout.screen_hero_items, "Hồ sơ gian hàng"),
    SELLER_CATALOG(R.layout.screen_seller_catalog, "Danh mục và tồn kho"),
    SELLER_EDIT(R.layout.screen_hero_items, "Mặt hàng"),
    SELLER_EARNINGS(R.layout.screen_hero_items, "Tiền hàng và chi trả"),
    DRIVER(R.layout.screen_hero_items_tools, "Nhận chuyến"),
    DRIVER_ROUTE(R.layout.screen_hero_tools_items, "Tuyến giao"),
    DRIVER_HANDOFF(R.layout.screen_hero_items, "Bàn giao"),
    DRIVER_PROFILE(R.layout.screen_hero_items, "Hồ sơ tài xế"),
    DRIVER_HISTORY(R.layout.screen_hero_tools_items, "Lịch sử và thu nhập"),
    ADMIN_ORDERS(R.layout.screen_hero_tools_items, "Tổng quan"),
    ADMIN_PARTNERS(R.layout.screen_hero_tools_items, "Duyệt đối tác"),
    ADMIN_AREAS(R.layout.screen_hero_tools_items, "Khu vực và khung giờ"),
    ADMIN_RULES(R.layout.screen_hero_items, "Phí giao và phân đơn"),
    ADMIN_ALERTS(R.layout.screen_hero_tools_items, "Cảnh báo vận hành"),
    ADMIN_COMPLAINTS(R.layout.screen_hero_items, "Khiếu nại và hoàn tiền"),
    ADMIN_PAYOUTS(R.layout.screen_hero_items, "Đối soát và chi trả");
    final int layout;
    final String title;

    Page(int layout, String title) {
      this.layout = layout;
      this.title = title;
    }

    boolean seller() {
      return ordinal() >= SELLER.ordinal() && ordinal() <= SELLER_EARNINGS.ordinal();
    }

    boolean driver() {
      return ordinal() >= DRIVER.ordinal() && ordinal() <= DRIVER_HISTORY.ordinal();
    }

    boolean admin() {
      return ordinal() >= ADMIN_ORDERS.ordinal();
    }

    boolean orderPage() {
      return this == TRACKING || this == RECEIPT || this == COMPLAINT || this == REVIEW;
    }
  }

  DemoStore data;
  private DemoAccounts accounts;
  private DemoOrders orderData;
  MarketViews ui;
  private View screen;
  private Page page;
  private Page cartBack = Page.SHOP,
      ordersBack = Page.SHOP,
      walletBack = Page.ACCOUNT,
      introBack = Page.LOGIN,
      addressBack = Page.ACCOUNT;
  private static final long ORPHAN_PHOTO_MIN_AGE_MS = 5L * 60L * 1000L;
  private static final long SPLASH_DURATION_MS = 1200L;
  private int orderId, stopIndex;
  private ImageUploadService imageUploadService;
  private OrderPhotoPicker photoPicker;
  private final Handler orderTimer = new Handler(Looper.getMainLooper());
  private boolean refreshingFromOrderListener;
  private final Runnable dispatchPending =
      () -> {
        if (orderData.dispatchDue(System.currentTimeMillis()) && showsOrderQueue()) refresh();
        scheduleDispatch();
      };
  private final DemoOrders.OrderListener orderListener =
      () -> {
        if (refreshingFromOrderListener || isFinishing() || isDestroyed()) return;
        if (showsOrderQueue()) {
          orderTimer.post(
              () -> {
                if (isFinishing() || isDestroyed() || !showsOrderQueue()) return;
                refreshingFromOrderListener = true;
                try {
                  refresh();
                } finally {
                  refreshingFromOrderListener = false;
                }
              });
        }
      };
  private String otpPhone = "";
  private Bundle registrationDraft;
  private SharedPreferences preferences;
  private View root;
  private FrameLayout host, headerLeft;
  private LinearLayout header, footer;
  private TextView headerTitle;
  private WelcomeScreen welcomeScreen;
  private ShopScreen shopScreen;
  private MealSuggestions meals;
  private CartScreen cartScreen;
  private OrderScreens orderScreens;
  private AccountScreens accountScreens;
  private String mediaOwner = "";

  public void chooseProfileAsset(com.example.grocergo.service.ImageCategory category) {
    mediaOwner = accounts.phone();
    photoPicker.choose(0, -1, category, -1, 1, true);
  }

  public void chooseListingPhoto(int id) {
    mediaOwner = accounts.phone();
    photoPicker.choose(0, -1, com.example.grocergo.service.ImageCategory.PRODUCT, id, 1, true);
  }

  private AuthScreens authScreens;
  private RegistrationScreen registrationScreen;
  private SellerScreens sellerScreens;
  private DriverScreens driverScreens;
  private AdminScreens admin;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    preferences = getSharedPreferences("grocergo_demo", MODE_PRIVATE);
    com.example.grocergo.data.RemoteActions.prepare(this, preferences);
    data = new DemoStore(preferences);
    accounts = data.accounts();
    orderData = data.orders();
    page = Page.SPLASH;
    orderId = orderData.latestNumber();
    if (state != null) {
      String savedPage = state.getString("page", page.name());
      if (savedPage.equals("INCIDENT")) page = Page.TRACKING;
      else if (savedPage.equals("DRIVER_INCIDENT")) page = Page.DRIVER_ROUTE;
      else page = Page.valueOf(savedPage);
      orderId = state.getInt("order", orderId);
      stopIndex = state.getInt("stop");
      otpPhone = state.getString("otpPhone", "");
      registrationDraft = state.getBundle("registrationDraft");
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
    imageUploadService =
        new ImageUploadService(this, new com.example.grocergo.service.ServerImageStorageProvider());
    photoPicker = new OrderPhotoPicker(this, ui, imageUploadService);
    if (state != null) photoPicker.restoreState(state);
    imageUploadService.cleanupUnreferencedAsync(
        orderData.referencedPhotoPaths(), ORPHAN_PHOTO_MIN_AGE_MS);
    host = findViewById(R.id.screen_host);
    footer = findViewById(R.id.app_footer);
    header = findViewById(R.id.app_header);
    headerLeft = findViewById(R.id.header_left);
    headerTitle = findViewById(R.id.header_title);
    welcomeScreen = new WelcomeScreen();
    if (state != null) welcomeScreen.setPage(state.getInt("introPage"));
    meals =
        new MealSuggestions(this, ui, data, getSharedPreferences("meal_cart_drafts", MODE_PRIVATE));
    shopScreen = new ShopScreen(ui, data, this, meals);
    if (state != null) shopScreen.restoreState(state);
    cartScreen = new CartScreen(ui, data, this, meals);
    orderScreens = new OrderScreens(ui, data, this);
    if (state != null) orderScreens.restoreComplaintDraft(state.getBundle("complaintDraft"));
    accountScreens = new AccountScreens(ui, data, this);
    authScreens = new AuthScreens(this, ui, accounts);
    registrationScreen = new RegistrationScreen(this, ui, accounts);
    sellerScreens = new SellerScreens(ui, data, this);
    driverScreens = new DriverScreens(ui, data, this);
    if (state != null) {
      orderScreens.setOrderFilter(state.getInt("orderFilter"));
      mediaOwner = state.getString("mediaOwner", "");
      sellerScreens.restoreProfileDraft(state.getStringArray("sellerProfileDraft"));
      driverScreens.restoreProfileDraft(state.getStringArray("driverProfileDraft"));
      accountScreens.restoreProfileDraft(state.getStringArray("profileDraft"));
      accountScreens.setEditingAddress(state.getInt("address", accountScreens.editingAddress()));
      sellerScreens.setEditingListing(state.getInt("listing", -1));
    }
    admin = new AdminScreens(this, ui, data);
    if (Build.VERSION.SDK_INT >= 33) {
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
    }
    if (getSharedPreferences("grocergo_server_v1", 0).getBoolean("goHome", false)) {
      getSharedPreferences("grocergo_server_v1", 0).edit().remove("goHome").apply();
      page = homePage();
    }
    com.example.grocergo.data.RemoteActions.attach(this);
    render(0);
  }

  private void prepareInsets(View root) {
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      WindowManager.LayoutParams params = getWindow().getAttributes();
      params.layoutInDisplayCutoutMode =
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
      getWindow().setAttributes(params);
      root.setOnApplyWindowInsetsListener(
          (view, insets) -> {
            Insets safe =
                insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(
                safe.left, safe.top, safe.right, Math.max(safe.bottom, keyboard.bottom));
            return insets;
          });
      root.requestApplyInsets();
    }
  }

  private void pageColors() {
    boolean dark = page == Page.SPLASH;
    boolean welcome = page == Page.WELCOME;
    boolean shop = page == Page.SHOP;
    if (dark) root.setBackgroundColor(getColor(R.color.market_dark));
    else
      root.setBackgroundResource(
          welcome ? R.drawable.bg_welcome : shop ? R.drawable.bg_shop_page : R.drawable.bg_page);
    if (Build.VERSION.SDK_INT >= 29) {
      getWindow().setNavigationBarContrastEnforced(!dark && !welcome);
    }
    if (Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController controller = getWindow().getInsetsController();
      int light =
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
              | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
      if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : light, light);
    } else {
      int status =
          dark
              ? R.color.market_dark
              : welcome ? R.color.market_ivory : shop ? R.color.shop_sage : R.color.page_sage;
      int navigation =
          dark || Build.VERSION.SDK_INT < 26
              ? R.color.market_dark
              : welcome ? R.color.market_tint : R.color.page_mint;
      getWindow().setStatusBarColor(getColor(status));
      getWindow().setNavigationBarColor(getColor(navigation));
      int light =
          View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
              | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
      getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : light);
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    state.putString("page", page.name());
    shopScreen.saveState(state);
    state.putInt("order", orderId);
    state.putInt("stop", stopIndex);
    photoPicker.saveState(state);
    state.putBundle("complaintDraft", orderScreens.complaintDraft());
    state.putInt("orderFilter", orderScreens.orderFilter());
    state.putString("mediaOwner", mediaOwner);
    state.putStringArray("sellerProfileDraft", sellerScreens.profileDraft());
    state.putStringArray("driverProfileDraft", driverScreens.profileDraft());
    state.putStringArray("profileDraft", accountScreens.profileDraft());
    state.putInt("address", accountScreens.editingAddress());
    state.putInt("listing", sellerScreens.editingListing());
    state.putString("otpPhone", otpPhone);
    state.putBundle("registrationDraft", registrationDraft);
    state.putString("cartBack", cartBack.name());
    state.putString("ordersBack", ordersBack.name());
    state.putString("walletBack", walletBack.name());
    state.putString("introBack", introBack.name());
    state.putInt("introPage", welcomeScreen.page());
    state.putString("addressBack", addressBack.name());
  }

  @Override
  protected void onStart() {
    super.onStart();
    com.example.grocergo.data.RemoteActions.resume(this);
    orderData.addListener(orderListener);
    dispatchPending.run();
  }

  @Override
  protected void onStop() {
    com.example.grocergo.data.RemoteActions.pause(this);
    orderData.removeListener(orderListener);
    orderTimer.removeCallbacks(dispatchPending);
    super.onStop();
  }

  private void scheduleDispatch() {
    orderTimer.removeCallbacks(dispatchPending);
    long next = orderData.nextDispatchAt();
    if (next != Long.MAX_VALUE)
      orderTimer.postDelayed(dispatchPending, Math.max(0, next - System.currentTimeMillis()));
  }

  public static boolean showsOrderQueue(Page target) {
    return target == Page.TRACKING
        || target == Page.ORDERS
        || target == Page.RECEIPT
        || target == Page.SELLER
        || target == Page.SELLER_DETAIL
        || target == Page.DRIVER
        || target == Page.DRIVER_ROUTE
        || target == Page.ADMIN_ORDERS
        || target == Page.ADMIN_COMPLAINTS;
  }

  private boolean showsOrderQueue() {
    return showsOrderQueue(page);
  }

  public void render(int scrollY) {
    if (!canOpen(page)) page = homePage();
    if ((page.orderPage()
            || page == Page.SELLER_DETAIL
            || page == Page.SELLER_WEIGH
            || page == Page.DRIVER_ROUTE
            || page == Page.DRIVER_HANDOFF)
        && orderData.findExact(orderId) == null) page = homePage();
    pageColors();
    TabDock previousDock = get(footer, R.id.tab_dock);
    installScreen();
    bindHeader();
    renderPage();
    bindTabs(previousDock);
    ScrollView scroll = screen.findViewById(R.id.page_scroll);
    if (scrollY > 0 && scroll != null) scroll.post(() -> scroll.scrollTo(0, scrollY));
  }

  // chọn màn hình khởi đầu theo vai trò và trạng thái duyệt hồ sơ
  private Page homePage() {
    if (!accounts.isSignedIn()) return Page.LOGIN;
    if (accounts.awaitsApproval()) return Page.APPROVAL;
    switch (accounts.role()) {
      case ADMIN:
        return Page.ADMIN_ORDERS;
      case SELLER:
        return Page.SELLER;
      case DRIVER:
        return Page.DRIVER;
      default:
        return Page.SHOP;
    }
  }

  // kiểm tra quyền truy cập trước khi mở màn hình của từng vai trò
  private boolean canOpen(Page target) {
    if (target == Page.SPLASH
        || target == Page.WELCOME
        || target == Page.LOGIN
        || target == Page.REGISTER
        || target == Page.OTP) return true;
    if (!accounts.isSignedIn()) return false;
    if (accounts.awaitsApproval()) return target == Page.APPROVAL;
    if (target == Page.APPROVAL) return false;
    switch (accounts.role()) {
      case ADMIN:
        return target.admin();
      case SELLER:
        return target.seller();
      case DRIVER:
        return target.driver();
      default:
        return !target.admin() && !target.seller() && !target.driver();
    }
  }

  private void installScreen() {
    host.removeAllViews();
    footer.removeAllViews();
    headerLeft.removeAllViews();
    screen = ui.inflate(page.layout, host);
    host.addView(screen);
  }

  private void bindHeader() {
    boolean showHeader = page != Page.SHOP && page != Page.SPLASH && page != Page.WELCOME;
    MarketViews.visible(header, showHeader);
    if (showHeader) {
      headerTitle.setText(page.title);
      if (page != Page.ACCOUNT && page != Page.ADMIN_ORDERS)
        ui.header(headerLeft, R.drawable.ic_back, "Quay lại", this::back);
    }
  }

  // gọi đúng module để gắn dữ liệu vào bố cục của màn hình hiện tại
  private void renderPage() {
    switch (page) {
      case SPLASH:
        View splash = screen;
        splash.postDelayed(
            () -> {
              if (screen == splash && !isFinishing() && !isDestroyed()) finishSplash();
            },
            SPLASH_DURATION_MS);
        break;
      case WELCOME:
        welcomeScreen.show(screen, introBack == Page.ACCOUNT, this::endIntro);
        break;
      case SHOP:
        shopScreen.showCatalog();
        break;
      case PRODUCT:
        shopScreen.showProduct();
        break;
      case CART:
        cartScreen.showCart();
        break;
      case CHECKOUT:
        cartScreen.showCheckout();
        break;
      case ORDERS:
        orderScreens.showOrders();
        break;
      case TRACKING:
        orderScreens.showTracking(order());
        break;
      case RECEIPT:
        orderScreens.showReceipt(order());
        break;
      case ACCOUNT:
        accountScreens.showAccount();
        break;
      case PROFILE:
        accountScreens.showProfile();
        break;
      case ADDRESSES:
        accountScreens.showAddresses();
        break;
      case WALLET:
        accountScreens.showWallet();
        break;
      case COMPLAINT:
        orderScreens.showComplaint(order());
        break;
      case REVIEW:
        orderScreens.showReview(order());
        break;
      case LOGIN:
        authScreens.showLogin(otpPhone, AdminStore.SAMPLE_PHONE.equals(otpPhone));
        break;
      case OTP:
        authScreens.showOtp(otpPhone, AuthScreens.sampleOtpForBuild(BuildConfig.DEBUG));
        break;
      case REGISTER:
        registrationScreen.show(
            otpPhone, registrationDraft == null ? new Bundle() : registrationDraft);
        break;
      case APPROVAL:
        registrationScreen.showApproval();
        break;
      case SELLER:
        sellerScreens.showOrders();
        break;
      case SELLER_DETAIL:
        sellerScreens.showStop(order(), stopIndex, false);
        break;
      case SELLER_WEIGH:
        sellerScreens.showStop(order(), stopIndex, true);
        break;
      case SELLER_PROFILE:
        sellerScreens.showProfile();
        break;
      case SELLER_CATALOG:
        sellerScreens.showCatalog();
        break;
      case SELLER_EDIT:
        sellerScreens.showListingEditor();
        break;
      case SELLER_EARNINGS:
        sellerScreens.showEarnings();
        break;
      case DRIVER:
        driverScreens.showTrips();
        break;
      case DRIVER_ROUTE:
        driverScreens.showRoute(order());
        break;
      case DRIVER_HANDOFF:
        driverScreens.showHandoff(order());
        break;
      case DRIVER_PROFILE:
        driverScreens.showProfile();
        break;
      case DRIVER_HISTORY:
        driverScreens.showHistory();
        break;
      case ADMIN_ORDERS:
        admin.orders();
        break;
      case ADMIN_PARTNERS:
        admin.partners();
        break;
      case ADMIN_AREAS:
        admin.areas();
        break;
      case ADMIN_RULES:
        admin.rules();
        break;
      case ADMIN_ALERTS:
        admin.alerts();
        break;
      case ADMIN_COMPLAINTS:
        admin.complaints();
        break;
      case ADMIN_PAYOUTS:
        admin.payouts();
        break;
    }
  }

  private void bindTabs(TabDock previousDock) {
    if (page == Page.SHOP || page == Page.CART || page == Page.ORDERS || page == Page.ACCOUNT)
      customerTabs().slideFrom(previousDock);
  }

  public void refresh() {
    ScrollView scroll = screen.findViewById(R.id.page_scroll);
    render(scroll == null ? 0 : scroll.getScrollY());
  }

  public void changed() {
    data.save();
    refresh();
  }

  public void navigate(Page target) {
    View focus = getCurrentFocus();
    if (focus != null) {
      ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(focus.getWindowToken(), 0);
      focus.clearFocus();
    }
    page = target;
    render(0);
  }

  public LinearLayout slot(int viewId) {
    return get(screen, viewId);
  }

  public View screen() {
    return screen;
  }

  private Order order() {
    return orderData.find(orderId);
  }

  public void openOrder(int id, Page target) {
    orderId = id;
    stopIndex = 0;
    navigate(target);
  }

  public void openSellerStop(int number, int index) {
    orderId = number;
    stopIndex = index;
    navigate(Page.SELLER_DETAIL);
  }

  public void shop() {
    shopScreen.resetCatalog();
    navigate(Page.SHOP);
  }

  public void cart() {
    if (page != Page.CART) {
      cartBack = page;
      navigate(Page.CART);
    }
  }

  public void orders() {
    ordersBack = page;
    navigate(Page.ORDERS);
  }

  public void wallet() {
    walletBack = page;
    navigate(Page.WALLET);
  }

  public void addresses() {
    addressBack = page;
    accountScreens.resetAddressForm();
    navigate(Page.ADDRESSES);
  }

  public void detail(int id) {
    shopScreen.selectProduct(id);
    navigate(Page.PRODUCT);
  }

  public void startIntro() {
    introBack = Page.ACCOUNT;
    welcomeScreen.setPage(0);
    navigate(Page.WELCOME);
  }

  private void endIntro() {
    preferences.edit().putBoolean("intro_seen", true).apply();
    navigate(introBack);
  }

  private void finishSplash() {
    boolean needsIntro = !accounts.isSignedIn() && !preferences.getBoolean("intro_seen", false);
    navigate(needsIntro ? Page.WELCOME : homePage());
  }

  public void customerLogin() {
    otpPhone = accounts.phone();
    navigate(Page.LOGIN);
  }

  public void adminLogin() {
    otpPhone = AdminStore.SAMPLE_PHONE;
    navigate(Page.LOGIN);
  }

  public void requestOtp(String phone) {
    if (!DemoAccounts.validPhone(phone)) return;
    if (com.example.grocergo.data.RemoteActions.enabled()) {
      com.example.grocergo.data.RemoteActions.lookup(phone);
      return;
    }
    if (!accounts.hasAccount(phone)) {
      startRegistration(phone);
      return;
    }
    registrationDraft = null;
    otpPhone = phone;
    navigate(Page.OTP);
  }

  public void startRegistration(String phone) {
    registrationDraft = new Bundle();
    otpPhone = phone;
    navigate(Page.REGISTER);
  }

  public void requestRegistration(String phone, Bundle draft) {
    DemoAccounts.Role role = DemoAccounts.Role.values()[draft.getInt("role")];
    String error = accounts.registrationError(phone, role);
    if (!error.isEmpty()) {
      Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
      return;
    }
    registrationDraft = draft;
    otpPhone = phone;
    navigate(Page.OTP);
  }

  public void finishLogin(String code) {
    if (page != Page.OTP) return;
    if (com.example.grocergo.data.RemoteActions.enabled()) {
      com.example.grocergo.data.RemoteActions.authenticate(otpPhone, code, registrationDraft);
      return;
    }
    if (!BuildConfig.DEBUG && DemoAccounts.SAMPLE_OTP.equals(code)) {
      Toast.makeText(this, "Chế độ OTP demo chỉ bật ở bản debug.", Toast.LENGTH_SHORT).show();
      return;
    }
    boolean signedIn =
        registrationDraft == null ? accounts.login(otpPhone, code) : registerPendingAccount(code);
    if (!signedIn) return;
    registrationDraft = null;
    orderId = orderData.latestNumber();
    stopIndex = 0;
    navigate(homePage());
  }

  private boolean registerPendingAccount(String code) {
    Bundle draft = registrationDraft;
    DemoAccounts.Role role = DemoAccounts.Role.values()[draft.getInt("role")];
    if (role == DemoAccounts.Role.SELLER) {
      if (!draft.containsKey("lat") || !draft.containsKey("lon")) return false;
      String detail =
          draft.getString("market")
              + " · Sạp "
              + draft.getString("booth")
              + " · "
              + new GeoPoint(draft.getDouble("lat"), draft.getDouble("lon")).label();
      return accounts.register(otpPhone, code, role, draft.getString("shop"), detail);
    }
    if (role == DemoAccounts.Role.DRIVER) {
      return accounts.register(
          otpPhone, code, role, draft.getString("driver"), draft.getString("plate"));
    }
    return accounts.register(otpPhone, code, role, "", "");
  }

  public void checkApproval() {
    navigate(homePage());
  }

  public void logout() {
    if (com.example.grocergo.data.RemoteActions.enabled()) {
      com.example.grocergo.data.RemoteActions.logout();
      return;
    }
    accounts.logout();
    otpPhone = "";
    registrationDraft = null;
    orderScreens.restoreComplaintDraft(null);
    navigate(Page.LOGIN);
  }

  public boolean addToCart(int id, int quantity, String note) {
    boolean added = data.add(id, quantity, note);
    if (com.example.grocergo.data.RemoteActions.enabled()) return added;
    Toast.makeText(
            this,
            added
                ? "Đã thêm " + data.marketProduct(id).name + " vào giỏ"
                : "Món hết hàng hoặc vượt giới hạn giỏ",
            Toast.LENGTH_SHORT)
        .show();
    return added;
  }

  public void placeOrder() {
    Order order = data.placeOrder();
    if (order == null) return;
    orderScreens.setOrderFilter(0);
    ordersBack = Page.SHOP;
    openOrder(order.number, Page.TRACKING);
    scheduleDispatch();
  }

  public ImageUploadService imageUploadService() {
    return imageUploadService;
  }

  public void onlineConnectionChanged() {
    if (page == Page.DRIVER) refresh();
  }

  public static boolean onlineSafeToRefresh(Page target) {
    return target == Page.SHOP
        || target == Page.ORDERS
        || target == Page.TRACKING
        || target == Page.RECEIPT
        || target == Page.SELLER
        || target == Page.SELLER_DETAIL
        || target == Page.SELLER_CATALOG
        || target == Page.WALLET
        || target == Page.DRIVER
        || target == Page.DRIVER_ROUTE
        || target == Page.ADMIN_ORDERS
        || target == Page.ADMIN_COMPLAINTS
        || target == Page.ADMIN_PARTNERS
        || target == Page.APPROVAL;
  }

  public boolean onlineSafeToRefresh() {
    return !meals.isConfirming() && onlineSafeToRefresh(page);
  }

  public void onlineOtpReady(String phone, boolean exists) {
    if (!exists) {
      startRegistration(phone);
      return;
    }
    registrationDraft = null;
    otpPhone = phone;
    navigate(Page.OTP);
  }

  public void onlineApplied(String operation, Object result) {
    if (operation.equals("admin.update")) {
      Toast.makeText(this, "Đã lưu thay đổi", Toast.LENGTH_SHORT).show();
    }
    if (operation.equals("saveDriverProfile")) {
      driverScreens.clearProfileDraft();
      page = Page.DRIVER;
      Toast.makeText(this, "Đã cập nhật hồ sơ", Toast.LENGTH_SHORT).show();
    }
    if (operation.equals("saveCustomerProfile")) {
      accountScreens.clearProfileDraft();
      page = Page.ACCOUNT;
      Toast.makeText(this, "Đã cập nhật hồ sơ", Toast.LENGTH_SHORT).show();
    }
    if (operation.equals("auth") || operation.equals("rejected")) {
      registrationDraft = null;
      getSharedPreferences("grocergo_server_v1", 0).edit().putBoolean("goHome", true).apply();
    }
    if (operation.equals("placeOrder") && result instanceof Number) {
      orderId = ((Number) result).intValue();
      stopIndex = 0;
      page = Page.TRACKING;
    }
    if (operation.equals("logout")) {
      page = Page.LOGIN;
      otpPhone = "";
      registrationDraft = null;
    }
    recreate();
  }

  public void chooseDeliveryPhoto() {
    chooseHandoverPhotos(false);
  }

  public void chooseHandoverPhotos(boolean replaceExisting) {
    Order current = order();
    int remaining = current.photos().remainingSlots(ImageCategory.HANDOVER, -1, replaceExisting);
    if (remaining <= 0) {
      Toast.makeText(
              this,
              "Đơn này đã đạt tối đa " + ImageCategory.HANDOVER.maxCount() + " ảnh bàn giao.",
              Toast.LENGTH_SHORT)
          .show();
      return;
    }
    photoPicker.chooseHandoverPhotos(current.number(), remaining, replaceExisting);
  }

  public void chooseScalePhoto(int line) {
    chooseScalePhotos(line, false);
  }

  public void chooseScalePhotos(int line, boolean replaceExisting) {
    Order current = order();
    int remaining = current.photos().remainingSlots(ImageCategory.SCALE, line, replaceExisting);
    if (remaining <= 0) {
      Toast.makeText(
              this,
              "Món này đã đạt tối đa " + ImageCategory.SCALE.maxCount() + " ảnh đồng hồ cân.",
              Toast.LENGTH_SHORT)
          .show();
      return;
    }
    photoPicker.chooseScalePhotos(current.number(), stopIndex, line, remaining, replaceExisting);
  }

  public void chooseComplaintPhoto() {
    chooseComplaintPhotos(false);
  }

  public void chooseComplaintPhotos(boolean replaceExisting) {
    Order current = order();
    int remaining = current.photos().remainingSlots(ImageCategory.COMPLAINT, -1, replaceExisting);
    if (remaining <= 0) {
      Toast.makeText(
              this,
              "Khiếu nại đã đạt tối đa " + ImageCategory.COMPLAINT.maxCount() + " ảnh bằng chứng.",
              Toast.LENGTH_SHORT)
          .show();
      return;
    }
    photoPicker.chooseComplaintPhotos(current.number(), remaining, replaceExisting);
  }

  public void chooseReviewPhotos(int targetIndex) {
    Order current = order();
    int remaining = current.photos().remainingSlots(ImageCategory.REVIEW, targetIndex, false);
    if (remaining <= 0) {
      Toast.makeText(
              this,
              "Chỉ đính kèm tối đa " + ImageCategory.REVIEW.maxCount() + " ảnh cho mỗi đánh giá.",
              Toast.LENGTH_SHORT)
          .show();
      return;
    }
    photoPicker.chooseReviewPhotos(current.number(), targetIndex, remaining, false);
  }

  public void removeReviewPhoto(Order order, int targetIndex, int photoIndex) {
    List<String> current = new java.util.ArrayList<>(order.photos().reviewPhotos(targetIndex));
    if (photoIndex < 0 || photoIndex >= current.size()) return;
    current.remove(photoIndex);
    List<String> replaced =
        orderData.attachPhotos(order, ImageCategory.REVIEW, targetIndex, current, true);
    imageUploadService.deleteReplacedIfUnusedAsync(replaced, orderData.referencedPhotoPaths());
    refresh();
  }

  public void reportOutOfStock(Order order, int stop, int line) {
    List<String> clearedPhotos = data.reportOutOfStock(order, stop, line);
    imageUploadService.deleteReplacedIfUnusedAsync(clearedPhotos, orderData.referencedPhotoPaths());
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    com.example.grocergo.ui.map.OsmMapPicker.onPermissionResult(request);
  }

  @Override
  @SuppressWarnings("deprecation")
  protected void onActivityResult(int request, int result, Intent response) {
    super.onActivityResult(request, result, response);
    photoPicker.handleActivityResult(
        request, result, response, this::existingPathsForRequest, this::onPhotosProcessed);
  }

  private Set<String> existingPathsForRequest(OrderPhotoPicker.PickRequest request) {
    Order target = orderData.findExact(request.orderNumber);
    if (target == null) return Collections.emptySet();
    return new LinkedHashSet<>(target.photos().photosFor(request.category, request.lineIndex));
  }

  // gắn ảnh vào đúng đơn và nhóm ban đầu; nếu người dùng đã chuyển màn hình thì dọn ngay file tạm
  // mới lưu
  private void onPhotosProcessed(
      OrderPhotoPicker.PickRequest request, ImageUploadService.BatchUploadResult batch) {
    if (!batch.hasSaved()) {
      Toast.makeText(this, batch.summaryMessage(), Toast.LENGTH_SHORT).show();
      return;
    }
    if (request.category == ImageCategory.AVATAR
        || request.category == ImageCategory.COVER
        || request.category == ImageCategory.PRODUCT) {
      if (!mediaOwner.equals(accounts.phone())) return;
      String source = batch.savedPaths().get(0);
      if (request.category == ImageCategory.PRODUCT && page == Page.SELLER_CATALOG)
        data.setListingPhoto(data.listing(request.lineIndex), source);
      else if (page == Page.PROFILE && request.category == ImageCategory.AVATAR)
        accountScreens.setProfilePhoto(source);
      else if (page == Page.DRIVER_PROFILE && request.category == ImageCategory.AVATAR)
        driverScreens.setProfilePhoto(source);
      else if (page == Page.SELLER_PROFILE) sellerScreens.setProfilePhoto(request.category, source);
      else return;
      refresh();
      return;
    }
    Order target = orderData.findExact(request.orderNumber);
    if (target == null || !canAttachRequest(request, target)) {
      imageUploadService.deleteStoredImages(batch.savedPaths());
      Toast.makeText(
              this, "Đã hủy đính kèm ảnh do trạng thái màn hình đã thay đổi.", Toast.LENGTH_SHORT)
          .show();
      return;
    }
    List<String> replaced =
        orderData.attachPhotos(
            target,
            request.category,
            request.lineIndex,
            batch.savedPaths(),
            request.replaceExisting);
    imageUploadService.deleteReplacedIfUnusedAsync(replaced, orderData.referencedPhotoPaths());
    if (batch.hasIssues() || batch.savedPaths().size() > 1) {
      Toast.makeText(this, batch.summaryMessage(), Toast.LENGTH_SHORT).show();
    }
    refresh();
  }

  // chỉ nhận ảnh khi đơn, màn hình và bước xử lý vẫn khớp hoàn toàn với yêu cầu đã mở
  private boolean canAttachRequest(OrderPhotoPicker.PickRequest request, Order target) {
    if (target.number() != orderId) return false;
    switch (request.category) {
      case SCALE:
        if (page != Page.SELLER_WEIGH
            || request.stopIndex != stopIndex
            || stopIndex < 0
            || stopIndex >= target.stops.size()) return false;
        Stop stop = target.stops.get(stopIndex);
        return stop.state == StopState.ACCEPTED && stop.lines.contains(request.lineIndex);
      case HANDOVER:
        return page == Page.DRIVER_HANDOFF && target.stage() == Stage.DELIVERING;
      case COMPLAINT:
        return page == Page.COMPLAINT
            && orderData.canSubmitComplaint(target, System.currentTimeMillis());
      case REVIEW:
        return page == Page.REVIEW && target.isDelivered() && !target.isReviewed();
      default:
        return false;
    }
  }

  public LinearLayout actionFooter() {
    return (LinearLayout) actionFooter(R.layout.view_footer);
  }

  public View actionFooter(int layout) {
    View content = ui.inflate(layout, footer);
    footer.addView(content);
    return content;
  }

  // API 33+ uses the native OnBackInvokedDispatcher registered in onCreate.
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Override
  @SuppressWarnings("deprecation")
  public void onBackPressed() {
    back();
  }

  // quay về màn hình nguồn theo từng luồng, như giỏ hàng hoặc ví
  public void back() {
    if (page == Page.ADMIN_RULES && admin.confirmDiscard(this::back)) return;
    switch (page) {
      case SPLASH:
        finishSplash();
        break;
      case WELCOME:
        if (!welcomeScreen.back(screen, introBack == Page.ACCOUNT)) endIntro();
        break;
      case SHOP:
        if (shopScreen.hasCatalogSelection()) shop();
        else finish();
        break;
      case PRODUCT:
      case ACCOUNT:
        navigate(Page.SHOP);
        break;
      case PROFILE:
        accountScreens.clearProfileDraft();
        navigate(Page.ACCOUNT);
        break;
      case CART:
        navigate(cartBack);
        break;
      case CHECKOUT:
        navigate(Page.CART);
        break;
      case ORDERS:
        navigate(ordersBack);
        break;
      case TRACKING:
        navigate(Page.ORDERS);
        break;
      case LOGIN:
        if (accounts.isSignedIn()) navigate(homePage());
        else finish();
        break;
      case REGISTER:
        navigate(Page.LOGIN);
        break;
      case APPROVAL:
        finish();
        break;
      case ADDRESSES:
        navigate(addressBack);
        break;
      case OTP:
        navigate(registrationDraft == null ? Page.LOGIN : Page.REGISTER);
        break;
      case WALLET:
        navigate(walletBack);
        break;
      case RECEIPT:
      case COMPLAINT:
      case REVIEW:
        navigate(Page.TRACKING);
        break;
      case SELLER:
      case DRIVER:
      case ADMIN_ORDERS:
        finish();
        break;
      case SELLER_DETAIL:
      case SELLER_PROFILE:
      case SELLER_CATALOG:
      case SELLER_EARNINGS:
        navigate(Page.SELLER);
        break;
      case SELLER_WEIGH:
        navigate(Page.SELLER_DETAIL);
        break;
      case SELLER_EDIT:
        navigate(Page.SELLER_CATALOG);
        break;
      case DRIVER_ROUTE:
      case DRIVER_PROFILE:
      case DRIVER_HISTORY:
        navigate(Page.DRIVER);
        break;
      case DRIVER_HANDOFF:
        navigate(Page.DRIVER_ROUTE);
        break;
      case ADMIN_PARTNERS:
      case ADMIN_AREAS:
      case ADMIN_RULES:
      case ADMIN_ALERTS:
      case ADMIN_COMPLAINTS:
      case ADMIN_PAYOUTS:
        navigate(Page.ADMIN_ORDERS);
        break;
    }
  }

  private TabDock customerTabs() {
    TabDock dock = (TabDock) ui.inflate(R.layout.view_dock, footer);
    footer.addView(dock);
    dock.addTab("Đi chợ", R.drawable.ic_home, page == Page.SHOP, this::shop);
    View cartTab = dock.addTab("Giỏ", R.drawable.ic_cart, page == Page.CART, this::cart);
    dock.setBadge(cartTab, cartBadgeCount());
    dock.addTab(
        "Đơn hàng",
        R.drawable.ic_order,
        page == Page.ORDERS,
        () -> {
          ordersBack = Page.SHOP;
          orderScreens.setOrderFilter(0);
          navigate(Page.ORDERS);
        });
    dock.addTab(
        "Tài khoản", R.drawable.ic_user, page == Page.ACCOUNT, () -> navigate(Page.ACCOUNT));
    return dock;
  }

  private int cartBadgeCount() {
    int count = meals.ingredientCount();
    for (Line line : data.cartLines()) count += line.product().byWeight() ? 1 : line.quantity();
    return count;
  }

  public void updateCustomerTabs() {
    TabDock previousDock = get(footer, R.id.tab_dock);
    footer.removeAllViews();
    customerTabs().slideFrom(previousDock);
  }
}
