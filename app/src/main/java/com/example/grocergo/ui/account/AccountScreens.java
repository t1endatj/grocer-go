package com.example.grocergo.ui.account;

import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.example.grocergo.DemoAccounts;
import com.example.grocergo.DemoStore;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MarketViews;
import com.example.grocergo.R;
import java.util.List;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketViews.*;

// dựng màn tài khoản, địa chỉ giao, ví và xác thực mẫu
public final class AccountScreens {
    private static final int CLOSED_FORM=-2;
    private static final int NEW_ADDRESS=-1;

    private final MarketViews ui;
    private final DemoStore data;
    private final DemoAccounts accounts;
    private final MainActivity app;
    private int editingAddress=CLOSED_FORM;

    public AccountScreens(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        this.accounts=data.accounts();
        this.app=app;
    }

    public int editingAddress() { return editingAddress; }
    public void setEditingAddress(int index) { editingAddress=index; }
    public void resetAddressForm() { editingAddress=CLOSED_FORM; }

    public void showAccount() {
        boolean guest=!accounts.isSignedIn();
        text(app.screen(),R.id.account_name,guest?"Khách dùng thử":accounts.phone());
        text(app.screen(),R.id.account_status,guest?"Bạn có thể đi chợ trước khi đăng nhập.":
            accounts.isAdmin()?"Quản trị viên mẫu":"Đã đăng nhập");
        View signIn=get(app.screen(),R.id.account_sign_in);
        visible(signIn,guest);
        signIn.setOnClickListener(v -> app.customerLogin());
        View logout=get(app.screen(),R.id.account_logout);
        visible(logout,!guest);
        logout.setOnClickListener(v -> app.logout());

        LinearLayout links=get(app.screen(),R.id.account_links);
        ui.listLink(links,"Đơn hàng","Theo dõi đơn và xem biên nhận",R.drawable.ic_order,app::orders);
        ui.listLink(links,"Địa chỉ giao hàng","Quản lý nơi nhận hàng",R.drawable.ic_pin,app::addresses);
        ui.listLink(links,"Ví đi chợ","Xem số dư và nạp tiền mẫu",R.drawable.ic_card,app::wallet);

        LinearLayout settings=get(app.screen(),R.id.account_settings);
        ui.listLink(settings,"Giới thiệu ứng dụng","Xem lại phần mở đầu",R.drawable.ic_leaf,app::startIntro);
        if(accounts.isAdmin()) {
            ui.listLink(settings,"Mở trang quản trị","Công cụ vận hành mẫu",R.drawable.ic_user,() -> app.navigate(ADMIN_ORDERS));
        } else {
            ui.listLink(settings,"Đăng nhập quản trị mẫu","Dành cho tài khoản quản trị",R.drawable.ic_user,app::adminLogin);
        }
    }

    // chọn địa chỉ mặc định hoặc lưu địa chỉ mới kèm tọa độ đã ghim
    public void showAddresses() {
        LinearLayout items=get(app.screen(),R.id.items);
        List<Address> addresses=data.deliveryAddresses();
        for(int i=0;i<addresses.size();i++) {
            final int index=i;
            Address address=addresses.get(i);
            LinearLayout card=ui.card(items);
            ui.title(card,address.name);
            ui.note(card,address.street);
            if(address.point!=null) ui.note(card,address.point.label());
            if(index==data.selectedAddress()) ui.badge(card,"Mặc định");
            LinearLayout row=ui.row(card,4);
            ui.smallAction(row,"Sửa",() -> { editingAddress=index; app.refresh(); focusAddressForm(); });
            if(index!=data.selectedAddress()) ui.smallAction(row,"Chọn địa chỉ này",() -> { data.selectAddress(index); app.refresh(); });
        }
        LinearLayout tools=get(app.screen(),R.id.tools);
        if(editingAddress==CLOSED_FORM) {
            ui.button(tools,"Thêm địa chỉ",() -> { editingAddress=NEW_ADDRESS; app.refresh(); focusAddressForm(); });
            return;
        }
        Address address=editingAddress>=0?addresses.get(editingAddress):null;
        LinearLayout form=ui.card(tools);
        ui.title(form,address==null?"Địa chỉ mới":"Sửa địa chỉ");
        Field name=ui.field(form,"Tên gợi nhớ",address==null?"":address.name,InputType.TYPE_CLASS_TEXT,32,false);
        Field street=ui.field(form,"Địa chỉ",address==null?"":address.street,InputType.TYPE_CLASS_TEXT,180,false);
        GeoPoint[] point={address==null?null:address.point};
        Button location=ui.button(form,point[0]==null?"Ghim vị trí trên bản đồ":point[0].label(),() -> {},true);
        Button save=ui.button(form,"Lưu địa chỉ",() -> {
            data.saveDeliveryAddress(editingAddress,name.value(),street.value(),point[0]);
            resetAddressForm();
            app.navigate(ADDRESSES);
        });
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty()&&!street.value().isEmpty()&&point[0]!=null);
        location.setOnClickListener(v -> LocationPicker.show(ui,form,point[0],selected -> {
            point[0]=selected;
            location.setText("Đã ghim · "+selected.label());
            validate.run();
        }));
        ui.watch(name.entry,v -> validate.run()); ui.watch(street.entry,v -> validate.run()); validate.run();
        ui.button(form,"Hủy",() -> { resetAddressForm(); app.navigate(ADDRESSES); },true);
    }

    private void focusAddressForm() {
        ScrollView scroll=get(app.screen(),R.id.page_scroll);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    public void showWallet() {
        ui.hero(get(app.screen(),R.id.hero),"Ví đi chợ",money(data.walletBalance()),"Số dư khả dụng · Dữ liệu mẫu",R.drawable.ic_card);
        LinearLayout items=ui.card(get(app.screen(),R.id.items));
        ui.note(items,"Khoản tạm giữ được đối chiếu khi giao xong hoặc trả về ví khi hủy đơn.");
        ui.button(items,"Nạp 200.000đ mẫu",() -> { data.topUpWallet(); app.refresh(); });
    }

    public void showLogin(String pendingPhone,boolean adminLogin) {
        ui.hero(get(app.screen(),R.id.hero),"Đi chợ online","Chào bạn","Đăng nhập hoặc đăng ký bằng số điện thoại.",R.drawable.market_basket);
        LinearLayout card=ui.card(get(app.screen(),R.id.items));
        Field phone=ui.field(card,"Số điện thoại",pendingPhone.isEmpty()?accounts.phone():pendingPhone,InputType.TYPE_CLASS_PHONE,10,false);
        ui.note(card,"Bản mẫu dùng OTP hiển thị trong app.");
        if(adminLogin) ui.badge(card,"Quản trị viên mẫu");
        Button next=ui.button(card,"Tiếp tục",() -> app.requestOtp(digits(phone.value())));
        ui.button(card,"Tạo tài khoản",() -> app.startRegistration(digits(phone.value())),true);
        ui.button(card,"Tài khoản dùng thử",() -> ui.pick("Tài khoản dùng thử",accounts.demoAccounts(),-1,
            index -> phone.entry.setText(accounts.demoPhone(index))),true);
        Runnable validate=() -> { String digits=digits(phone.value()); next.setEnabled(digits.length()==10&&digits.startsWith("0")); };
        ui.watch(phone.entry,v -> validate.run()); validate.run();
    }

    public void showOtp(String pendingPhone,String code) {
        ui.hero(get(app.screen(),R.id.hero),"Số điện thoại",pendingPhone,"Nhập mã để hoàn tất đăng nhập mẫu.",R.drawable.ic_user);
        LinearLayout card=ui.card(get(app.screen(),R.id.items));
        ui.title(card,"Mã thử: "+code);
        Field field=ui.field(card,"Mã OTP","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD,6,false);
        Button confirm=ui.button(card,"Xác nhận",() -> app.finishLogin(field.value()));
        confirm.setEnabled(false);
        ui.watch(field.entry,value -> {
            confirm.setEnabled(value.equals(code));
            field.helper(value.length()==code.length()&&!value.equals(code)?"Mã chưa đúng.":"",true,ui.color(R.color.muted));
        });
    }
}
