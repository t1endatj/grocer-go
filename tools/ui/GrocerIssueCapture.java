package com.example.grocergo.capture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ScrollView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MainActivity.Page;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.model.MarketData.Order;
import com.example.grocergo.model.MarketData.Stop;
import com.example.grocergo.model.MarketData.StopState;
import com.example.grocergo.ui.customer.AccountScreens;
import com.example.grocergo.ui.customer.WelcomeScreen;
import com.example.grocergo.ui.seller.SellerScreens;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.util.Calendar;
import java.util.List;

/** Chụp UI thật của APK develop, dùng dữ liệu demo trên emulator riêng. */
public class GrocerIssueCapture extends Instrumentation {
  private MainActivity app;
  private DemoStore data;
  private DemoAccounts accounts;
  private File output;
  private PrintWriter index;
  private int sequence;
  private Order delivered, active;

  private Object field(Object owner, String name) {
    try {
      Field value = owner.getClass().getDeclaredField(name);
      value.setAccessible(true);
      return value.get(owner);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private void set(Object owner, String name, Object value) {
    try {
      Field target = owner.getClass().getDeclaredField(name);
      target.setAccessible(true);
      target.set(owner, value);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private void login(String phone) {
    if (!accounts.login(phone, "123456"))
      throw new IllegalStateException("Demo login failed: " + phone);
  }

  private void onUi(Runnable action) {
    runOnMainSync(action);
    waitForIdleSync();
  }

  @Override
  public void onCreate(Bundle arguments) {
    super.onCreate(arguments);
    start();
  }

  @Override
  public void onStart() {
    Bundle result = new Bundle();
    try {
      Intent intent = new Intent(Intent.ACTION_MAIN);
      intent.setClassName(getTargetContext().getPackageName(), "com.example.grocergo.MainActivity");
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      app = (MainActivity) startActivitySync(intent);
      waitForIdleSync();
      Thread.sleep(1800);
      output = app.getExternalFilesDir("issue-screenshots");
      output.mkdirs();
      index = new PrintWriter(new File(output, "INDEX.tsv"), "UTF-8");
      index.println("file\tpage\tvariant\tpart");
      onUi(this::fixtures);
      interactions();

      page(Page.SPLASH, "launch", null);
      for (int step = 0; step < 3; step++) {
        final int selected = step;
        page(
            Page.WELCOME,
            "onboarding-" + (step + 1),
            () -> ((WelcomeScreen) field(app, "welcomeScreen")).setPage(selected));
      }
      page(
          Page.LOGIN,
          "customer",
          () -> {
            accounts.logout();
            set(app, "otpPhone", "");
          });
      page(Page.LOGIN, "admin", () -> set(app, "otpPhone", AdminStore.SAMPLE_PHONE));
      page(Page.OTP, "demo", () -> set(app, "otpPhone", "0900000000"));
      for (int role = 0; role < 3; role++) {
        final int selected = role;
        page(
            Page.REGISTER,
            new String[] {"customer", "seller", "driver"}[role],
            () -> {
              Bundle draft = new Bundle();
              draft.putInt("role", selected);
              set(app, "registrationDraft", draft);
              set(app, "otpPhone", "0901234567");
            });
      }
      page(Page.APPROVAL, "pending", () -> login("0900000006"));
      page(
          Page.APPROVAL,
          "rejected",
          () -> data.admin().partner("S05").status = AdminStore.PartnerStatus.REJECTED);
      onUi(
          () -> {
            data.admin().partner("S05").status = AdminStore.PartnerStatus.PENDING;
            login("0900000000");
          });

      page(Page.SHOP, "home", null);
      page(Page.PRODUCT, "cucumber", () -> app.detail(1));
      for (int id : new int[] {6, 10007, 10008, 10009, 10010, 10011, 10012, 10013})
        page(Page.PRODUCT, "reference-" + id, () -> app.detail(id));
      page(Page.CART, "filled", null);
      page(Page.CHECKOUT, "tomorrow", null);
      page(Page.ORDERS, "all", null);
      page(Page.TRACKING, "delivered", () -> set(app, "orderId", 1000));
      page(Page.RECEIPT, "settlement", null);
      page(Page.COMPLAINT, "form", null);
      page(Page.REVIEW, "form", null);
      page(Page.ACCOUNT, "customer", null);
      page(Page.PROFILE, "customer-profile", null);
      page(Page.ADDRESSES, "list", null);
      page(
          Page.ADDRESSES,
          "new-address",
          () -> ((AccountScreens) field(app, "accountScreens")).setEditingAddress(-1));
      onUi(() -> ((AccountScreens) field(app, "accountScreens")).resetAddressForm());
      page(Page.WALLET, "balance", null);

      onUi(() -> login("0900000002"));
      page(Page.SELLER, "orders", null);
      page(
          Page.SELLER_DETAIL,
          "accepted",
          () -> {
            set(app, "orderId", 1001);
            set(app, "stopIndex", sellerStop());
          });
      page(Page.SELLER_WEIGH, "weight-form", null);
      page(
          Page.SELLER_PROFILE,
          "profile",
          () ->
              data.saveSellerProfile(
                  new String[] {
                    "Sạp Rau Cô Lan",
                    "Chợ Thảo Điền",
                    "12",
                    "0900000002",
                    "06:00–18:00",
                    "Rau quả tươi mỗi ngày",
                    "Rau quả",
                    "",
                    ""
                  }));
      page(Page.SELLER_CATALOG, "listings", null);
      page(
          Page.SELLER_EDIT,
          "new-product",
          () -> ((SellerScreens) field(app, "sellerScreens")).setEditingListing(-1));
      page(
          Page.SELLER_EDIT,
          "edit-product",
          () ->
              ((SellerScreens) field(app, "sellerScreens"))
                  .setEditingListing(data.sellerListings().get(0).id));
      page(Page.SELLER_EARNINGS, "settlement", null);

      onUi(
          () -> {
            login("0900000007");
            for (Stop stop : active.stops) stop.state = StopState.READY;
          });
      page(Page.DRIVER, "available-trips", null);
      page(Page.DRIVER, "offline", () -> data.setDriverOnline(false));
      onUi(() -> data.setDriverOnline(true));
      page(
          Page.DRIVER_ROUTE,
          "collecting",
          () -> {
            active.claimed = true;
            set(app, "orderId", 1001);
          });
      page(
          Page.DRIVER_HANDOFF,
          "handover",
          () -> {
            for (Stop stop : active.stops) stop.state = StopState.PICKED;
          });
      page(Page.DRIVER_PROFILE, "profile", null);
      page(Page.DRIVER_HISTORY, "history", null);
      page(
          Page.DRIVER_HISTORY,
          "income",
          () -> set(field(app, "driverScreens"), "incomeMode", true));

      onUi(
          () -> {
            login("0900000001");
            delivered.complaint = "Một phần rau bị dập, cần đối chiếu ảnh và hoàn tiền.";
            delivered.complaintLine = 0;
            delivered.complainantPhone = "0900000000";
          });
      for (Page target :
          new Page[] {
            Page.ADMIN_ORDERS,
            Page.ADMIN_PARTNERS,
            Page.ADMIN_AREAS,
            Page.ADMIN_RULES,
            Page.ADMIN_ALERTS,
            Page.ADMIN_COMPLAINTS,
            Page.ADMIN_PAYOUTS
          }) page(target, "admin", null);
      index.close();
      result.putString("output", output.toString());
      result.putInt("images", sequence);
      finish(Activity.RESULT_OK, result);
    } catch (Throwable error) {
      if (index != null) {
        index.println("ERROR\t" + error);
        index.close();
      }
      result.putString("error", android.util.Log.getStackTraceString(error));
      finish(Activity.RESULT_CANCELED, result);
    }
  }

  // Dữ liệu nằm trong máy ảo mới; không gọi backend sản xuất hay sửa APK.
  @SuppressWarnings("unchecked")
  private void fixtures() {
    try {
      Field online = com.example.grocergo.data.RemoteActions.class.getDeclaredField("configured");
      online.setAccessible(true);
      online.setBoolean(null, false);
      Field token = com.example.grocergo.data.RemoteActions.class.getDeclaredField("token");
      token.setAccessible(true);
      token.set(null, "");
    } catch (Exception error) {
      throw new RuntimeException(error);
    }
    data = (DemoStore) field(app, "data");
    accounts = data.accounts();
    login("0900000000");
    data.add(1, 500, "Chọn rau tươi");
    data.add(4, 500, "Làm sạch cá");
    Calendar tomorrow = Calendar.getInstance();
    tomorrow.add(Calendar.DAY_OF_YEAR, 1);
    tomorrow.set(Calendar.HOUR_OF_DAY, 0);
    tomorrow.set(Calendar.MINUTE, 0);
    tomorrow.set(Calendar.SECOND, 0);
    tomorrow.set(Calendar.MILLISECOND, 0);
    data.chooseDelivery(tomorrow.getTimeInMillis(), data.deliverySlots().get(0).label);
    delivered = data.orders().find(1000);
    delivered.deliveredAt = System.currentTimeMillis() - 600000;
    delivered.dispatchDriver = "Nguyễn Minh An";
    delivered.dispatchDriverId = "T01";
    active = new Order(1001, delivered.lines, delivered.address, 0, 0, 0, delivered.fees);
    active.dispatchStarted = true;
    active.dispatchDriver = "Nguyễn Minh An";
    active.dispatchDriverId = "T01";
    active.scheduledWindow = "Ngày mai · 08:30 – 09:30";
    for (Stop stop : active.stops) stop.state = StopState.ACCEPTED;
    for (int i = 0; i < active.weights.length; i++) {
      active.weights[i] = 500;
      active.actualPrices[i] = active.expectedPrice(i, 500);
    }
    ((List<Order>) field(data.orders(), "orders")).add(0, active);
  }

  private int sellerStop() {
    for (int i = 0; i < active.stops.size(); i++)
      if (active.stops.get(i).shop.equals(accounts.partnerName())) return i;
    throw new IllegalStateException("Seller stop missing");
  }

  private void edits(View root, List<android.widget.EditText> output) {
    if (root instanceof android.widget.EditText) output.add((android.widget.EditText) root);
    if (root instanceof android.view.ViewGroup)
      for (int i = 0; i < ((android.view.ViewGroup) root).getChildCount(); i++)
        edits(((android.view.ViewGroup) root).getChildAt(i), output);
  }

  private android.widget.Switch firstSwitch(View root) {
    if (root instanceof android.widget.Switch) return (android.widget.Switch) root;
    if (root instanceof android.view.ViewGroup)
      for (int i = 0; i < ((android.view.ViewGroup) root).getChildCount(); i++) {
        android.widget.Switch found = firstSwitch(((android.view.ViewGroup) root).getChildAt(i));
        if (found != null) return found;
      }
    return null;
  }

  private void interactions() throws Exception {
    onUi(
        () -> {
          login("0900000000");
          ((AccountScreens) field(app, "accountScreens")).clearProfileDraft();
          app.navigate(Page.PROFILE);
        });
    onUi(
        () -> {
          List<android.widget.EditText> inputs = new java.util.ArrayList<>();
          edits(app.screen(), inputs);
          require(inputs.size() == 2, "Expected name and email inputs");
          android.widget.TextView save = findText(app.getWindow().getDecorView(), "Lưu thay đổi");
          require(save != null && !save.isEnabled(), "Unchanged profile must not save");
          inputs.get(0).setText("Khách UI " + System.currentTimeMillis());
          inputs.get(1).setText("bad@");
          require(!save.isEnabled(), "Invalid email enabled save");
          inputs.get(1).setText("ui@example.com");
          require(save.isEnabled(), "Valid profile cannot save");
          save.performClick();
          require(accounts.customerProfile()[1].equals("ui@example.com"), "Profile did not save");
        });
    onUi(
        () -> {
          login("0900000007");
          app.navigate(Page.DRIVER);
        });
    onUi(
        () -> {
          android.widget.Switch toggle = firstSwitch(app.screen());
          require(toggle != null, "Driver online switch missing");
          toggle.performClick();
          require(!data.driverOnline(), "Offline toggle failed");
          require(findText(app.screen(), "Bạn đang Offline") != null, "Offline reminder missing");
        });
    onUi(
        () -> {
          firstSwitch(app.screen()).performClick();
          require(data.driverOnline(), "Online toggle failed");
          login("0900000002");
          app.navigate(Page.SELLER_CATALOG);
        });
    onUi(
        () -> {
          List<android.widget.EditText> inputs = new java.util.ArrayList<>();
          edits(app.screen(), inputs);
          require(!inputs.isEmpty(), "Inventory search missing");
          inputs.get(0).setText("no-such-product-987654");
        });
    onUi(
        () ->
            require(
                findText(app.screen(), "Chưa có món phù hợp") != null,
                "Inventory search did not filter"));
    onUi(
        () -> {
          List<android.widget.EditText> inputs = new java.util.ArrayList<>();
          edits(app.screen(), inputs);
          inputs.get(0).setText("");
          login("0900000001");
          app.navigate(Page.ADMIN_RULES);
        });
    onUi(
        () -> {
          android.widget.TextView save = findText(app.getWindow().getDecorView(), "Lưu thay đổi");
          require(save != null && !save.isEnabled(), "Unchanged rules enabled save");
          List<android.widget.EditText> inputs = new java.util.ArrayList<>();
          edits(app.screen(), inputs);
          inputs.get(4).setText("101");
          require(!save.isEnabled(), "Invalid commission enabled save");
          inputs.get(4).setText("6");
          require(save.isEnabled(), "Valid changed rules cannot save");
          inputs.get(4).setText("5");
          login("0900000000");
        });
    Bundle checks = new Bundle();
    checks.putString(
        "interaction_checks",
        "profile validation/save, driver offline/online, inventory search, rules validation");
    sendStatus(0, checks);
  }

  private android.widget.TextView findText(View root, String label) {
    if (root instanceof android.widget.TextView
        && label.equals(((android.widget.TextView) root).getText().toString()))
      return (android.widget.TextView) root;
    if (root instanceof android.view.ViewGroup)
      for (int i = 0; i < ((android.view.ViewGroup) root).getChildCount(); i++) {
        android.widget.TextView value =
            findText(((android.view.ViewGroup) root).getChildAt(i), label);
        if (value != null) return value;
      }
    return null;
  }

  private void require(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }

  private void checkPage(Page target) {
    if (target == Page.LOGIN)
      require(
          findText(app.screen(), "Đăng nhập quản trị") == null, "Duplicate admin login remains");
    if (target == Page.ADMIN_ORDERS) {
      require(findText(app.screen(), "Công cụ quản trị") != null, "Dashboard tools missing");
      require(
          findText(app.screen(), "Đơn đã đặt trên Android") == null,
          "Demo dashboard title remains");
    }
    if (target == Page.DRIVER) {
      require(
          findText(app.getWindow().getDecorView(), "Đăng xuất") != null,
          "Driver footer logout missing");
      for (String label : new String[] {"Hồ sơ tài xế", "Lịch sử chuyến", "Thu nhập"})
        require(findText(app.screen(), label) != null, "Missing driver action: " + label);
    }
    if (target == Page.PROFILE) {
      require(findText(app.screen(), "Họ và tên") != null, "Dedicated profile form missing");
      require(
          findText(app.screen(), "Email liên hệ (không bắt buộc)") != null, "Email field missing");
    }
    if (target == Page.PRODUCT) {
      require(findText(app.screen(), "Thông tin cơ bản") != null, "Product groups missing");
    }
  }

  private void page(Page target, String variant, Runnable setup) throws Exception {
    onUi(
        () -> {
          if (setup != null) setup.run();
          app.navigate(target);
        });
    Thread.sleep(target == Page.SPLASH ? 180 : 350);
    onUi(() -> checkPage(target));
    if (field(app, "page") != target)
      throw new IllegalStateException("Redirected from " + target + " to " + field(app, "page"));
    int scrollId = app.getResources().getIdentifier("page_scroll", "id", app.getPackageName());
    ScrollView scroll = app.screen().findViewById(scrollId);
    int part = 1;
    while (true) {
      String file =
          String.format(
              java.util.Locale.ROOT,
              "%03d_%s_%s_%02d.png",
              ++sequence,
              target.name(),
              variant,
              part);
      Bitmap bitmap = getUiAutomation().takeScreenshot();
      if (bitmap == null) throw new IllegalStateException("No screenshot for " + target);
      try (FileOutputStream stream = new FileOutputStream(new File(output, file))) {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
      }
      bitmap.recycle();
      index.println(file + "\t" + target.name() + "\t" + variant + "\t" + part);
      index.flush();
      Bundle progress = new Bundle();
      progress.putString("captured", file);
      sendStatus(0, progress);
      if (scroll == null || !scroll.canScrollVertically(1)) break;
      if (part >= 12) throw new IllegalStateException("Page too long: " + target);
      onUi(() -> scroll.scrollBy(0, Math.max(1, scroll.getHeight() - 120)));
      Thread.sleep(180);
      part++;
    }
  }
}
