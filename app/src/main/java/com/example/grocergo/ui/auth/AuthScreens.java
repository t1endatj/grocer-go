package com.example.grocergo.ui.auth;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.MarketViews.Field;
import static com.example.grocergo.MainActivity.Page.OTP;
import static com.example.grocergo.util.Formatters.digits;

public final class AuthScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;

    public AuthScreens(MainActivity app) {
        this.app = app;
        this.ui = app.ui;
        this.data = app.data;
    }

    public void login() {
        ui.hero(app.slot(R.id.hero), "Đi chợ online", "Chào bạn", "Đăng nhập hoặc đăng ký bằng số điện thoại.", R.drawable.market_basket);
        LinearLayout card = ui.card(app.slot(R.id.items));
        Field phone = ui.field(card, "Số điện thoại", app.otpPhone.isEmpty() ? data.phone : app.otpPhone, InputType.TYPE_CLASS_PHONE, 10, false);
        ui.note(card, "Bản mẫu dùng OTP hiển thị trong app.");
        if (AdminStore.SAMPLE_PHONE.equals(app.otpPhone)) ui.badge(card, "Quản trị viên mẫu");
        Button next = ui.button(card, "Tiếp tục", () -> { app.otpPhone = digits(phone.value()); app.navigate(OTP); });
        Runnable validate = () -> { String d = digits(phone.value()); next.setEnabled(d.length() == 10 && d.startsWith("0")); };
        ui.watch(phone.entry, v -> validate.run());
        validate.run();
    }

    public void otp() {
        String code = MainActivity.SAMPLE_OTP;
        ui.hero(app.slot(R.id.hero), "Số điện thoại", app.otpPhone, "Nhập mã để hoàn tất đăng nhập mẫu.", R.drawable.ic_user);
        LinearLayout card = ui.card(app.slot(R.id.items));
        ui.title(card, "Mã thử: " + code);
        Field field = ui.field(card, "Mã OTP", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, 6, false);
        Button confirm = ui.button(card, "Xác nhận", () -> app.finishLogin(field.value()));
        confirm.setEnabled(false);
        ui.watch(field.entry, value -> {
            confirm.setEnabled(value.equals(code));
            field.helper(value.length() == code.length() && !value.equals(code) ? "Mã chưa đúng." : "", true, ui.color(R.color.muted));
        });
    }
}
