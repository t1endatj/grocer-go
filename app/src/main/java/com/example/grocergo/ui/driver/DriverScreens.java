package com.example.grocergo.ui.driver;

import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import com.example.grocergo.DemoStore;
import com.example.grocergo.DemoOrders;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MarketViews;
import com.example.grocergo.R;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.OrderPhotos;
import java.util.ArrayList;
import java.util.List;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketViews.get;

// dựng các màn nhận chuyến, lấy hàng, bàn giao và lịch sử của tài xế
public final class DriverScreens {
    private final MarketViews ui;
    private final DemoStore data;
    private final DemoOrders orders;
    private final MainActivity app;

    public DriverScreens(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        orders=data.orders();
        this.app=app;
    }

    public void showProfile() {
        String[] values=data.driverProfile();
        ui.hero(get(app.screen(),R.id.hero),"Hồ sơ dùng thử",values[0],"Đã xác minh giấy tờ và ký quỹ mẫu.",R.drawable.ic_truck);
        ui.profileForm(get(app.screen(),R.id.items),new String[]{"Tên tài xế","Biển số","Phương tiện"},values,
            orders.driverRating(),updated -> {
                data.saveDriverProfile(updated);
                app.back();
            });
    }

    public void showTrips() {
        ui.hero(get(app.screen(),R.id.hero),"Tài xế","Nhận chuyến",
            "Các chuyến mở nhận khi tất cả điểm lấy đã chuẩn bị xong.",R.drawable.ic_truck);
        LinearLayout items=get(app.screen(),R.id.items);
        ui.heading(items,"Chờ tài xế","",null);
        boolean busy=orders.hasActiveTrip();
        if(busy) ui.note(ui.card(items),"Hoàn tất chuyến đang giao trước khi nhận chuyến mới.");
        boolean hasWaiting=false;
        for(Order order:orders.history()) {
            if(!order.allReady() || order.isClaimed() || order.isDelivered() || !availableToDriver(order)) continue;
            hasWaiting=true;
            tripCard(items,order,true,busy);
        }
        if(!hasWaiting) ui.note(ui.card(items),"Chưa có chuyến chờ nhận.");
        boolean hasActive=false;
        for(Order order:orders.history()) {
            if(!order.isClaimed() || order.isDelivered() || !availableToDriver(order)) continue;
            if(!hasActive) ui.heading(items,"Đang thực hiện","",null);
            hasActive=true;
            tripCard(items,order,false,false);
        }
        LinearLayout tools=get(app.screen(),R.id.tools);
        ui.link(tools,"Hồ sơ tài xế","Giấy tờ, phương tiện và ký quỹ mẫu",R.drawable.ic_user,() -> app.navigate(DRIVER_PROFILE));
        ui.link(tools,"Lịch sử và thu nhập","Xem các chuyến đã bàn giao",R.drawable.ic_clock,() -> app.navigate(DRIVER_HISTORY));
        ui.button(tools,"Đăng xuất",app::logout,true);
    }

    private boolean availableToDriver(Order order) {
        return order.driverName().isEmpty() || order.driverName().equals(data.accounts().partnerName());
    }

    private void tripCard(LinearLayout items,Order order,boolean waiting,boolean locked) {
        LinearLayout card=ui.card(items);
        ui.title(card,"Chuyến "+order.code());
        ui.note(card,order.address().street);
        Quote quote=order.currentQuote();
        ui.note(card,quote.route()+" · "+order.window());
        ui.price(card,"Tiền chuyến mẫu",quote.delivery,false);
        ui.button(card,waiting?(locked?"Đang có chuyến":"Nhận chuyến"):"Mở tuyến giao",() -> {
            if(waiting && !orders.claimTrip(order)) { app.refresh(); return; }
            app.openOrder(order.number(),DRIVER_ROUTE);
        }).setEnabled(!locked);
    }

    public void showRoute(Order order) {
        Stage stage=order.stage();
        Quote quote=order.currentQuote();
        ui.hero(get(app.screen(),R.id.hero),"Chuyến "+order.code(),stage.title(),quote.route()+" · "+order.window(),R.drawable.ic_truck);
        LinearLayout tools=get(app.screen(),R.id.tools),items=get(app.screen(),R.id.items);
        if(stage==Stage.DELIVERING || stage==Stage.DELIVERED)
            ui.link(tools,"Bàn giao",order.address().street,R.drawable.ic_pin,() -> app.navigate(DRIVER_HANDOFF));
        ui.heading(items,"Điểm lấy hàng · "+order.pickedCount()+"/"+order.stops().size(),"",null);
        List<Stop> stops=order.stops();
        for(int i=0;i<stops.size();i++) {
            Stop stop=stops.get(i);
            LinearLayout card=ui.card(items);
            ui.title(card,"Điểm "+(i+1)+" · "+stop.shop);
            ui.badge(card,stop.statusLabel());
            if(stage==Stage.COLLECTING && i==order.nextPickup()) pickupChecklist(card,order,i);
            else for(int line:stop.lineIndexes()) ui.orderFood(card,order,line,stop.isReady());
        }
    }

    // chỉ cho xác nhận điểm lấy khi tài xế đã đối chiếu đủ từng món
    private void pickupChecklist(LinearLayout card,Order order,int index) {
        List<CheckBox> checks=new ArrayList<>();
        for(int lineIndex:order.stops().get(index).lineIndexes()) {
            Line line=order.line(lineIndex);
            ui.divider(card);
            ui.orderFood(card,order,lineIndex,true);
            CheckBox check=new CheckBox(card.getContext());
            String amount=line.describe(order.weighedGrams(lineIndex));
            check.setText("Đã đối chiếu · "+amount);
            check.setContentDescription("Đã đối chiếu "+line.product().name+" · "+amount);
            check.setMinHeight(ui.dp(48));
            card.addView(check);
            checks.add(check);
        }
        Button confirm=ui.button(card,"Xác nhận đã lấy đủ hàng",() -> {
            orders.pickupStop(order,index);
            if(order.stage()==Stage.DELIVERING) app.render(0); else app.refresh();
        });
        confirm.setEnabled(false);
        for(CheckBox check:checks) check.setOnCheckedChangeListener((button,checked) -> {
            boolean complete=true;
            for(CheckBox entry:checks) complete &= entry.isChecked();
            confirm.setEnabled(complete);
        });
    }

    // bật xác nhận giao hàng sau khi đọc được ít nhất một ảnh bàn giao
    public void showHandoff(Order order) {
        ui.hero(get(app.screen(),R.id.hero),"Chuyến "+order.code(),order.isDelivered()?"Đã giao hàng":"Giao đến khách",order.window(),R.drawable.ic_truck);
        LinearLayout card=ui.card(get(app.screen(),R.id.items));
        ui.title(card,order.address().street);
        List<String> photos=order.handoverPhotos();
        if(order.isDelivered()) {
            OrderPhotos.showList(ui,card,photos,"Ảnh bàn giao");
            ui.badge(card,"Đã xác nhận bàn giao");
            return;
        }
        boolean hasPhoto=!photos.isEmpty();
        Button confirm=ui.button(app.actionFooter(),"Đã giao",() -> {
            orders.finishTrip(order);
            app.refresh();
        });
        confirm.setEnabled(false);
        OrderPhotos.showList(ui,card,photos,"Ảnh bàn giao",confirm::setEnabled);
        ui.note(card,hasPhoto?"Đã chọn "+photos.size()+" ảnh bàn giao.":"Đính kèm ảnh bàn giao để hoàn tất chuyến.");
        if(!hasPhoto) {
            ui.button(card,"Chọn ảnh bàn giao",() -> app.chooseHandoverPhotos(true),true);
        } else {
            if(photos.size()<ImageCategory.HANDOVER.maxCount()) {
                ui.button(card,"Thêm ảnh bàn giao ("+photos.size()+"/"+ImageCategory.HANDOVER.maxCount()+")",
                    () -> app.chooseHandoverPhotos(false),true);
            }
            ui.button(card,"Đổi ảnh bàn giao",() -> app.chooseHandoverPhotos(true),true);
        }
    }

    public void showHistory() {
        int count=0,sum=0;
        LinearLayout items=get(app.screen(),R.id.items);
        for(Order order:orders.history()) {
            if(!order.isDelivered() || order.driverName().isEmpty() || !availableToDriver(order)) continue;
            count++;
            sum+=order.currentQuote().delivery;
            ui.link(items,"Chuyến "+order.code(),order.address().name+" · Đã giao",R.drawable.ic_truck,
                () -> app.openOrder(order.number(),DRIVER_ROUTE));
        }
        ui.hero(get(app.screen(),R.id.hero),"Thu nhập chuyến mẫu",money(sum),count+" chuyến đã giao",R.drawable.ic_truck);
    }
}
