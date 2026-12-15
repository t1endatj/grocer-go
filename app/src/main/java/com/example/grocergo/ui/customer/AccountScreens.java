package com.example.grocergo.ui.customer;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.data.DemoWallet;
import com.example.grocergo.MainActivity;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import com.example.grocergo.ui.map.OsmMapPicker;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static com.example.grocergo.util.Formatters.money;

import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;

// dựng màn tài khoản, địa chỉ giao, ví và xác thực mẫu
public final class AccountScreens {
    private static final int CLOSED_FORM=-2;
    private static final int NEW_ADDRESS=-1;

    private final MarketViews ui;
    private final DemoStore data;
    private final DemoAccounts accounts;
    private final MainActivity app;
    private int editingAddress=CLOSED_FORM;
    private int walletAmountIndex=2;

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
        String name=accounts.customerName();
        text(app.screen(),R.id.account_name,name.isEmpty()?"Khách hàng":name);
        text(app.screen(),R.id.account_status,guest?"Đăng nhập để lưu thông tin":accounts.phone());
        View edit=get(app.screen(),R.id.account_edit);
        visible(edit,!guest);
        edit.setOnClickListener(v -> editProfile());
        View signIn=get(app.screen(),R.id.account_sign_in);
        visible(signIn,guest);
        signIn.setOnClickListener(v -> app.customerLogin());
        View logout=get(app.screen(),R.id.account_logout);
        visible(logout,!guest);
        logout.setOnClickListener(v -> new AlertDialog.Builder(app).setTitle("Đăng xuất?")
            .setMessage("Bạn có thể đăng nhập lại bằng số điện thoại này.")
            .setNegativeButton("Ở lại",null).setPositiveButton("Đăng xuất",(dialog,which) -> app.logout()).show());

        LinearLayout links=get(app.screen(),R.id.account_links);
        ui.listLink(links,"Đơn hàng","Theo dõi đơn và xem biên nhận",R.drawable.ic_order,app::orders);
        ui.listLink(links,"Địa chỉ giao hàng","Quản lý nơi nhận hàng",R.drawable.ic_pin,app::addresses);
        ui.listLink(links,"Ví đi chợ","Xem số dư và nạp tiền",R.drawable.ic_card,app::wallet);

        LinearLayout settings=get(app.screen(),R.id.account_settings);
        ui.listLink(settings,"Giới thiệu ứng dụng","Xem lại phần mở đầu",R.drawable.ic_leaf,app::startIntro);
    }

    private void editProfile() {
        LinearLayout form=(LinearLayout)ui.inflate(R.layout.view_stack,null);
        form.setPadding(ui.dp(20),ui.dp(4),ui.dp(20),ui.dp(12));
        Field name=ui.field(form,"Tên hiển thị",accounts.customerName(),InputType.TYPE_CLASS_TEXT
            |InputType.TYPE_TEXT_FLAG_CAP_WORDS,48,false);
        ui.note(form,"Số điện thoại · "+accounts.phone());
        AlertDialog dialog=new AlertDialog.Builder(app).setTitle("Sửa thông tin tài khoản").setView(form)
            .setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).show();
        Button save=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty());
        save.setOnClickListener(v -> {
            if(!accounts.saveCustomerName(name.value())) return;
            dialog.dismiss();
            app.refresh();
        });
        ui.watch(name.entry,value -> validate.run());
        validate.run();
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
        location.setOnClickListener(v -> OsmMapPicker.show(ui,form,point[0],selected -> {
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
        DemoWallet wallet=data.wallet();
        text(app.screen(),R.id.wallet_balance,money(wallet.balance()));
        int held=wallet.heldAmount();
        TextView heldLabel=get(app.screen(),R.id.wallet_held);
        visible(heldLabel,held>0);
        heldLabel.setText("Đang tạm giữ · "+money(held));
        bindTopUp(wallet);
        bindWalletHistory(wallet.history());
    }

    private void bindTopUp(DemoWallet wallet) {
        LinearLayout card=ui.card(app.slot(R.id.wallet_top_up));
        ui.title(card,"Nạp vào ví");
        int[] amounts=DemoWallet.amounts();
        String[] labels=new String[amounts.length];
        for(int i=0;i<amounts.length;i++) labels[i]=money(amounts[i]);
        Button choice=ui.button(card,labels[walletAmountIndex]+" ▾",() -> {},true);
        choice.setOnClickListener(v -> ui.pick("Chọn mức nạp",labels,walletAmountIndex,index -> {
            walletAmountIndex=index;
            choice.setText(labels[index]+" ▾");
        }));
        ui.button(card,"Nạp tiền",() -> {
            if(wallet.topUp(amounts[walletAmountIndex])) app.refresh();
            else Toast.makeText(app,"Ví đã đạt giới hạn nạp tiền.",Toast.LENGTH_SHORT).show();
        });
        ui.note(card,"Tiền tạm giữ sẽ được hoàn về ví nếu bạn hủy đơn.");
    }

    private void bindWalletHistory(List<DemoWallet.Entry> entries) {
        LinearLayout section=app.slot(R.id.wallet_history);
        ui.heading(section,"Lịch sử giao dịch","",null);
        LinearLayout card=ui.card(section);
        if(entries.isEmpty()) {
            ui.note(card,"Chưa có giao dịch.");
            return;
        }
        SimpleDateFormat date=new SimpleDateFormat("HH:mm · dd/MM/yyyy",Locale.forLanguageTag("vi-VN"));
        for(int i=0;i<entries.size();i++) {
            DemoWallet.Entry entry=entries.get(i);
            if(i>0) ui.divider(card);
            TextView amount=ui.price(card,entry.title,entry.amount,false);
            if(entry.amount>0) {
                amount.setText("+"+money(entry.amount));
                amount.setTextColor(ui.color(R.color.action_green));
            }
            String details=entry.detail;
            if(entry.time>0) details+=(details.isEmpty()?"":" · ")+date.format(new Date(entry.time));
            if(!details.isEmpty()) ui.note(card,details);
        }
    }
}
