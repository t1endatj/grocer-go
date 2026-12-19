package com.example.grocergo.ui.auth;

import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import com.example.grocergo.data.DemoAccounts;
import com.example.grocergo.data.DemoAccounts.Role;
import com.example.grocergo.MainActivity;
import com.example.grocergo.model.MarketData.GeoPoint;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import com.example.grocergo.ui.map.OsmMapPicker;

import static com.example.grocergo.util.Formatters.digits;
import static com.example.grocergo.ui.common.MarketViews.visible;

// thu thập thông tin đăng ký theo vai trò và hiển thị trạng thái duyệt đối tác
public final class RegistrationScreen {
    private static final Role[] SELF_REGISTRATION={Role.CUSTOMER,Role.SELLER,Role.DRIVER};
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoAccounts accounts;

    public RegistrationScreen(MainActivity app,MarketViews ui,DemoAccounts accounts) {
        this.app=app;
        this.ui=ui;
        this.accounts=accounts;
    }

    public void show(String phone,Bundle draft) {
        ui.hero(app.slot(R.id.hero),"Tài khoản","Tạo tài khoản",
            "Chọn vai trò để bắt đầu.",R.drawable.ic_user);
        LinearLayout card=ui.card(app.slot(R.id.items));
        Role[] roles=SELF_REGISTRATION;
        int[] selected={Math.max(0,Math.min(roles.length-1,draft.getInt("role")))};
        GeoPoint[] location={draft.containsKey("lat")?new GeoPoint(draft.getDouble("lat"),draft.getDouble("lon")):null};
        String[] labels=new String[roles.length];
        for(int i=0;i<roles.length;i++) labels[i]=roles[i].label;
        Button role=ui.button(card,labels[selected[0]]+" ▾",() -> {},true);
        MarketViews.Field number=ui.field(card,"Số điện thoại",phone,InputType.TYPE_CLASS_PHONE,10,false);

        LinearLayout seller=ui.row(card,0);
        seller.setOrientation(LinearLayout.VERTICAL);
        MarketViews.Field shop=field(seller,"Tên gian hàng",draft,"shop");
        MarketViews.Field market=field(seller,"Tên chợ",draft,"market");
        MarketViews.Field booth=field(seller,"Số sạp",draft,"booth");
        Button point=ui.button(seller,location[0]==null?"Ghim vị trí sạp":location[0].label(),() -> {},true);

        LinearLayout driver=ui.row(card,0);
        driver.setOrientation(LinearLayout.VERTICAL);
        MarketViews.Field driverName=field(driver,"Họ và tên",draft,"driver");
        MarketViews.Field plate=field(driver,"Biển số xe",draft,"plate");

        Button submit=ui.button(app.actionFooter(),"Tiếp tục xác thực",() -> {
            Bundle state=new Bundle();
            state.putInt("role",roles[selected[0]].ordinal());
            if(location[0]!=null) {
                state.putDouble("lat",location[0].lat);
                state.putDouble("lon",location[0].lon);
            }
            state.putString("shop",shop.value());
            state.putString("market",market.value());
            state.putString("booth",booth.value());
            state.putString("driver",driverName.value());
            state.putString("plate",plate.value());
            app.requestRegistration(digits(number.value()),state);
        });
        Runnable update=() -> {
            Role chosen=roles[selected[0]];
            visible(seller,chosen==Role.SELLER);
            visible(driver,chosen==Role.DRIVER);
            boolean complete=chosen!=Role.SELLER || (!shop.value().isEmpty() && !market.value().isEmpty()
                && !booth.value().isEmpty() && location[0]!=null);
            if(chosen==Role.DRIVER) complete=!driverName.value().isEmpty() && !plate.value().isEmpty();
            submit.setEnabled(complete && digits(number.value()).matches("0[0-9]{9}"));
        };
        role.setOnClickListener(v -> ui.pick("Vai trò",labels,selected[0],index -> {
            selected[0]=index;
            role.setText(labels[index]+" ▾");
            update.run();
        }));
        point.setOnClickListener(v -> OsmMapPicker.show(ui,seller,location[0],entry -> {
            location[0]=entry;
            draft.putDouble("lat",entry.lat);
            draft.putDouble("lon",entry.lon);
            point.setText("Đã ghim · "+entry.label());
            update.run();
        }));
        for(MarketViews.Field input:new MarketViews.Field[]{number,shop,market,booth,driverName,plate}) {
            ui.watch(input.entry,value -> update.run());
        }
        update.run();
    }

    public void showApproval() {
        boolean rejected=accounts.approvalRejected();
        ui.hero(app.slot(R.id.hero),accounts.role().label,rejected?"Hồ sơ chưa được duyệt":"Đang chờ duyệt",
            rejected?"Hồ sơ đã bị Admin từ chối.":"Hồ sơ đã gửi đến Admin. Màn làm việc sẽ mở sau khi được duyệt.",
            accounts.role()==Role.SELLER?R.drawable.ic_shop:R.drawable.ic_truck);
        LinearLayout card=ui.card(app.slot(R.id.items));
        ui.title(card,accounts.partnerName());
        ui.note(card,accounts.phone());
        if(!rejected) ui.button(card,"Kiểm tra trạng thái",app::checkApproval,true);
        ui.logoutAction(app.actionFooter(), "Đăng xuất", app::logout);
    }

    private MarketViews.Field field(LinearLayout target,String name,Bundle draft,String key) {
        return ui.field(target,name,draft.getString(key,""),InputType.TYPE_CLASS_TEXT,60,false);
    }
}
