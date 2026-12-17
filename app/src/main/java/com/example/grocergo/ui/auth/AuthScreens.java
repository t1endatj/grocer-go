package com.example.grocergo.ui.auth;

import static com.example.grocergo.ui.common.MarketViews.get;
import static com.example.grocergo.util.Formatters.digits;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.MarketViews.Field;

// nhập số điện thoại và kiểm tra mã đăng nhập mẫu
public final class AuthScreens {
  private final MainActivity app;
  private final MarketViews ui;
  private final DemoAccounts accounts;

  public AuthScreens(MainActivity app, MarketViews ui, DemoAccounts accounts) {
    this.app = app;
    this.ui = ui;
    this.accounts = accounts;
  }

  public void showLogin(String pendingPhone, boolean adminLogin) {
    ui.hero(
        get(app.screen(), R.id.hero),
        "Đi chợ online",
        "Chào bạn",
        "Đăng nhập hoặc đăng ký bằng số điện thoại.",
        R.drawable.market_basket);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    Field phone =
        ui.field(
            card,
            "Số điện thoại",
            pendingPhone.isEmpty() ? accounts.phone() : pendingPhone,
            InputType.TYPE_CLASS_PHONE,
            10,
            false);
    ui.note(card, "Bản mẫu dùng OTP hiển thị trong app.");
    if (adminLogin) ui.badge(card, "Quản trị viên mẫu");
    Button next = ui.button(card, "Tiếp tục", () -> app.requestOtp(digits(phone.value())));
    ui.button(card, "Tạo tài khoản", () -> app.startRegistration(digits(phone.value())), true);
    ui.button(
        card,
        "Tài khoản dùng thử",
        () ->
            ui.pick(
                "Tài khoản dùng thử",
                accounts.demoAccounts(),
                -1,
                index -> phone.entry.setText(accounts.demoPhone(index))),
        true);
    Runnable validate =
        () -> {
          String digits = digits(phone.value());
          next.setEnabled(digits.length() == 10 && digits.startsWith("0"));
        };
    ui.watch(phone.entry, v -> validate.run());
    validate.run();
  }

  public void showOtp(String pendingPhone, String code) {
    ui.hero(
        get(app.screen(), R.id.hero),
        "Số điện thoại",
        pendingPhone,
        "Nhập mã để hoàn tất đăng nhập mẫu.",
        R.drawable.ic_user);
    LinearLayout card = ui.card(get(app.screen(), R.id.items));
    ui.title(card, "Mã thử: " + code);
    Field field =
        ui.field(
            card,
            "Mã OTP",
            "",
            InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            6,
            false);
    Button confirm = ui.button(card, "Xác nhận", () -> app.finishLogin(field.value()));
    confirm.setEnabled(false);
    ui.watch(
        field.entry,
        value -> {
          confirm.setEnabled(value.equals(code));
          field.helper(
              value.length() == code.length() && !value.equals(code) ? "Mã chưa đúng." : "",
              true,
              ui.color(R.color.muted));
        });
  }
}
