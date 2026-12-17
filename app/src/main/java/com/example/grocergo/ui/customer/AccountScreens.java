package com.example.grocergo.ui.customer;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;
import static com.example.grocergo.util.Formatters.money;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.data.DemoWallet;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.map.OsmMapPicker;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

// dựng màn tài khoản, địa chỉ giao, ví và xác thực mẫu
public final class AccountScreens {
  private static final int CLOSED_FORM = -2;
  private static final int NEW_ADDRESS = -1;

  private final MarketViews ui;
  private final DemoStore data;
  private final DemoAccounts accounts;
  private final MainActivity app;
  private int editingAddress = CLOSED_FORM;
  private int walletAmountIndex = 2;
  private String[] profileDraft;

  public String[] profileDraft() {
    return profileDraft;
  }

  public void restoreProfileDraft(String[] values) {
    profileDraft = values;
  }

  public void clearProfileDraft() {
    profileDraft = null;
  }

  public void setProfilePhoto(String source) {
    if (profileDraft == null) profileDraft = accounts.customerProfile();
    profileDraft[4] = source;
  }

  public AccountScreens(MarketViews ui, DemoStore data, MainActivity app) {
    this.ui = ui;
    this.data = data;
    this.accounts = data.accounts();
    this.app = app;
  }

  public int editingAddress() {
    return editingAddress;
  }

  public void setEditingAddress(int index) {
    editingAddress = index;
  }

  public void resetAddressForm() {
    editingAddress = CLOSED_FORM;
  }

  public void showAccount() {
    boolean guest = !accounts.isSignedIn();
    String name = accounts.customerName();
    text(app.screen(), R.id.account_name, name.isEmpty() ? "Khách hàng" : name);
    com.example.grocergo.ui.common.OrderPhotos.bindThumbnail(
        get(app.screen(), R.id.account_avatar), accounts.customerProfile()[4]);
    text(
        app.screen(), R.id.account_status, guest ? "Đăng nhập để lưu thông tin" : accounts.phone());
    View edit = get(app.screen(), R.id.account_edit);
    visible(edit, !guest);
    edit.setOnClickListener(v -> editProfile());
    View signIn = get(app.screen(), R.id.account_sign_in);
    visible(signIn, guest);
    signIn.setOnClickListener(v -> app.customerLogin());
    View logout = get(app.screen(), R.id.account_logout);
    visible(logout, !guest);
    logout.setOnClickListener(
        v ->
            new AlertDialog.Builder(app)
                .setTitle("Đăng xuất?")
                .setMessage("Bạn có thể đăng nhập lại bằng số điện thoại này.")
                .setNegativeButton("Ở lại", null)
                .setPositiveButton("Đăng xuất", (dialog, which) -> app.logout())
                .show());

    LinearLayout links = get(app.screen(), R.id.account_links);
    ui.listLink(
        links, "Đơn hàng", "Theo dõi đơn và xem biên nhận", R.drawable.ic_order, app::orders);
    ui.listLink(
        links, "Địa chỉ giao hàng", "Quản lý nơi nhận hàng", R.drawable.ic_pin, app::addresses);
    ui.listLink(links, "Ví đi chợ", "Xem số dư và nạp tiền", R.drawable.ic_card, app::wallet);

    LinearLayout settings = get(app.screen(), R.id.account_settings);
    ui.listLink(
        settings,
        "Giới thiệu ứng dụng",
        "Xem lại phần mở đầu",
        R.drawable.ic_leaf,
        app::startIntro);
  }

  private void editProfile() {
    profileDraft = accounts.customerProfile();
    app.navigate(PROFILE);
  }

  public void showProfile() {
    if (profileDraft == null) profileDraft = accounts.customerProfile();
    String[] saved = accounts.customerProfile();
    LinearLayout card = ui.card(app.slot(R.id.items));
    ui.title(card, "Thông tin cá nhân");
    android.widget.ImageView avatar = new android.widget.ImageView(app);
    avatar.setImageResource(R.drawable.ic_user);
    card.addView(avatar, new LinearLayout.LayoutParams(ui.dp(80), ui.dp(80)));
    com.example.grocergo.ui.common.OrderPhotos.bindThumbnail(avatar, profileDraft[4]);
    ui.button(
        card,
        "Đổi ảnh đại diện",
        () -> app.chooseProfileAsset(com.example.grocergo.service.ImageCategory.AVATAR),
        true);
    Field name =
        ui.field(
            card,
            "Họ và tên",
            profileDraft[0],
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            48,
            false);
    ui.body(card, "Số điện thoại · " + accounts.phone());
    ui.note(card, "Số điện thoại là định danh đăng nhập và không thể sửa tại đây.");
    Field email =
        ui.field(
            card,
            "Email liên hệ (không bắt buộc)",
            profileDraft[1],
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            100,
            false);
    ui.note(card, "Email này chỉ dùng liên hệ, không thay đổi phương thức đăng nhập bằng OTP.");
    Button birth =
        ui.button(
            card, profileDraft[2].isEmpty() ? "Chọn ngày sinh" : profileDraft[2], () -> {}, true);
    birth.setOnClickListener(
        v -> {
          java.util.Calendar date = java.util.Calendar.getInstance();
          try {
            if (!profileDraft[2].isEmpty())
              date.setTime(
                  new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(profileDraft[2]));
          } catch (Exception ignored) {
          }
          android.app.DatePickerDialog picker =
              new android.app.DatePickerDialog(
                  app,
                  (view, year, month, day) -> {
                    profileDraft[2] =
                        String.format(Locale.ROOT, "%04d-%02d-%02d", year, month + 1, day);
                    birth.setText(profileDraft[2]);
                  },
                  date.get(java.util.Calendar.YEAR),
                  date.get(java.util.Calendar.MONTH),
                  date.get(java.util.Calendar.DAY_OF_MONTH));
          picker.getDatePicker().setMaxDate(System.currentTimeMillis());
          picker.show();
        });
    String[] genders = {"Chưa cung cấp", "Nữ", "Nam", "Khác"};
    Button gender = ui.button(card, profileDraft[3], () -> {}, true);
    Button save =
        ui.button(
            app.actionFooter(),
            "Lưu thay đổi",
            () -> {
              if (accounts.saveCustomerProfile(profileDraft.clone())
                  && !com.example.grocergo.data.RemoteActions.enabled()) {
                clearProfileDraft();
                Toast.makeText(app, "Đã cập nhật hồ sơ", Toast.LENGTH_SHORT).show();
                app.navigate(ACCOUNT);
              }
            });
    Runnable validate =
        () -> {
          profileDraft[0] = name.value();
          profileDraft[1] = email.value();
          boolean valid = DemoAccounts.validProfile(profileDraft);
          save.setEnabled(valid && !java.util.Arrays.equals(profileDraft, saved));
          email.entry.setError(
              !DemoAccounts.validEmail(email.value()) ? "Email chưa hợp lệ" : null);
        };
    gender.setOnClickListener(
        v ->
            ui.pick(
                "Giới tính",
                genders,
                java.util.Arrays.asList(genders).indexOf(profileDraft[3]),
                index -> {
                  profileDraft[3] = genders[index];
                  gender.setText(genders[index]);
                  validate.run();
                }));
    ui.watch(name.entry, v -> validate.run());
    ui.watch(email.entry, v -> validate.run());
    birth.addTextChangedListener(
        new android.text.TextWatcher() {
          public void beforeTextChanged(CharSequence s, int st, int c, int a) {}

          public void onTextChanged(CharSequence s, int st, int before, int count) {
            validate.run();
          }

          public void afterTextChanged(android.text.Editable e) {}
        });
    ui.button(
        card,
        "Hủy",
        () -> {
          clearProfileDraft();
          app.navigate(ACCOUNT);
        },
        true);
    validate.run();
  }

  // chọn địa chỉ mặc định hoặc lưu địa chỉ mới kèm tọa độ đã ghim
  public void showAddresses() {
    LinearLayout items = get(app.screen(), R.id.items);
    List<Address> addresses = data.deliveryAddresses();
    for (int i = 0; i < addresses.size(); i++) {
      final int index = i;
      Address address = addresses.get(i);
      LinearLayout card = ui.card(items);
      ui.title(card, address.name);
      ui.note(card, address.street);
      if (index == data.selectedAddress()) ui.badge(card, "Mặc định");
      LinearLayout row = ui.row(card, 4);
      ui.smallAction(
          row,
          "Sửa",
          () -> {
            editingAddress = index;
            app.refresh();
            focusAddressForm();
          });
      if (index != data.selectedAddress())
        ui.smallAction(
            row,
            "Chọn địa chỉ này",
            () -> {
              data.selectAddress(index);
              app.refresh();
            });
    }
    LinearLayout tools = get(app.screen(), R.id.tools);
    if (editingAddress == CLOSED_FORM) {
      ui.button(
          tools,
          "Thêm địa chỉ",
          () -> {
            editingAddress = NEW_ADDRESS;
            app.refresh();
            focusAddressForm();
          });
      return;
    }
    Address address = editingAddress >= 0 ? addresses.get(editingAddress) : null;
    LinearLayout form = ui.card(tools);
    ui.title(form, address == null ? "Địa chỉ mới" : "Sửa địa chỉ");
    Field name =
        ui.field(
            form,
            "Tên gợi nhớ",
            address == null ? "" : address.name,
            InputType.TYPE_CLASS_TEXT,
            32,
            false);
    Field street =
        ui.field(
            form,
            "Địa chỉ",
            address == null ? "" : address.street,
            InputType.TYPE_CLASS_TEXT,
            180,
            false);
    GeoPoint[] point = {address == null ? null : address.point};
    Button location =
        ui.button(
            form,
            point[0] == null ? "Ghim vị trí trên bản đồ" : "Đã ghim vị trí · Đổi",
            () -> {},
            true);
    Button save =
        ui.button(
            form,
            "Lưu địa chỉ",
            () -> {
              data.saveDeliveryAddress(editingAddress, name.value(), street.value(), point[0]);
              resetAddressForm();
              app.navigate(ADDRESSES);
            });
    Runnable validate =
        () ->
            save.setEnabled(
                !name.value().isEmpty() && !street.value().isEmpty() && point[0] != null);
    location.setOnClickListener(
        v ->
            OsmMapPicker.show(
                ui,
                form,
                point[0],
                selected -> {
                  point[0] = selected;
                  location.setText("Đã ghim vị trí · Đổi");
                  String before = street.value();
                  com.example.grocergo.ui.map.AddressLookup.reverse(
                      app,
                      selected,
                      label -> {
                        if (app.isFinishing()
                            || !street.entry.isAttachedToWindow()
                            || point[0] != selected
                            || label.isEmpty()) return;
                        if (street.value().isEmpty() && before.isEmpty())
                          street.entry.setText(label);
                        else
                          new AlertDialog.Builder(app)
                              .setTitle("Dùng địa chỉ từ bản đồ?")
                              .setMessage(label)
                              .setNegativeButton("Giữ địa chỉ đã nhập", null)
                              .setPositiveButton(
                                  "Dùng địa chỉ này", (d, w) -> street.entry.setText(label))
                              .show();
                      });
                  validate.run();
                }));
    ui.watch(name.entry, v -> validate.run());
    ui.watch(street.entry, v -> validate.run());
    validate.run();
    ui.button(
        form,
        "Hủy",
        () -> {
          resetAddressForm();
          app.navigate(ADDRESSES);
        },
        true);
  }

  private void focusAddressForm() {
    ScrollView scroll = get(app.screen(), R.id.page_scroll);
    scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
  }

  public void showWallet() {
    DemoWallet wallet = data.wallet();
    text(app.screen(), R.id.wallet_balance, money(wallet.balance()));
    int held = wallet.heldAmount();
    TextView heldLabel = get(app.screen(), R.id.wallet_held);
    visible(heldLabel, held > 0);
    heldLabel.setText("Đang tạm giữ · " + money(held));
    bindTopUp(wallet);
    bindWalletHistory(wallet.history());
  }

  private void bindTopUp(DemoWallet wallet) {
    LinearLayout card = ui.card(app.slot(R.id.wallet_top_up));
    ui.title(card, "Nạp vào ví thử nghiệm");
    ui.note(card, "Chưa kết nối ngân hàng/QR. Số dư này chỉ dùng thử, không phải tiền thật.");
    int[] amounts = DemoWallet.amounts();
    String[] labels = new String[amounts.length];
    for (int i = 0; i < amounts.length; i++) labels[i] = money(amounts[i]);
    Button choice = ui.button(card, labels[walletAmountIndex] + " ▾", () -> {}, true);
    choice.setOnClickListener(
        v ->
            ui.pick(
                "Chọn mức nạp",
                labels,
                walletAmountIndex,
                index -> {
                  walletAmountIndex = index;
                  choice.setText(labels[index] + " ▾");
                }));
    ui.button(
        card,
        "Nạp thử nghiệm",
        () ->
            new AlertDialog.Builder(app)
                .setTitle("Xác nhận nạp thử nghiệm")
                .setMessage(
                    money(amounts[walletAmountIndex])
                        + " · Ví thử nghiệm, không thu tiền ngân hàng.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton(
                    "Xác nhận",
                    (d, w) -> {
                      if (wallet.topUp(amounts[walletAmountIndex])) app.refresh();
                      else
                        Toast.makeText(app, "Ví đã đạt giới hạn nạp tiền.", Toast.LENGTH_SHORT)
                            .show();
                    })
                .show());
    ui.note(card, "Tiền tạm giữ sẽ được hoàn về ví nếu bạn hủy đơn.");
  }

  private void bindWalletHistory(List<DemoWallet.Entry> entries) {
    LinearLayout section = app.slot(R.id.wallet_history);
    ui.heading(section, "Lịch sử giao dịch", "", null);
    LinearLayout card = ui.card(section);
    if (entries.isEmpty()) {
      ui.note(card, "Chưa có giao dịch.");
      return;
    }
    SimpleDateFormat date =
        new SimpleDateFormat("HH:mm · dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));
    for (int i = 0; i < entries.size(); i++) {
      DemoWallet.Entry entry = entries.get(i);
      if (i > 0) ui.divider(card);
      TextView amount = ui.price(card, entry.title, entry.amount, false);
      if (entry.amount > 0) {
        amount.setText("+" + money(entry.amount));
        amount.setTextColor(ui.color(R.color.action_green));
      }
      String details = entry.detail;
      if (entry.time > 0)
        details += (details.isEmpty() ? "" : " · ") + date.format(new Date(entry.time));
      if (!details.isEmpty()) ui.note(card, details);
      ui.note(card, entry.id + " · Thành công");
      amount.setOnClickListener(
          v ->
              new AlertDialog.Builder(app)
                  .setTitle(entry.title)
                  .setMessage(
                      entry.id
                          + "\n"
                          + money(entry.amount)
                          + "\nThành công\n"
                          + entry.detail
                          + "\n"
                          + date.format(new Date(entry.time)))
                  .setPositiveButton("Đóng", null)
                  .show());
    }
  }
}
