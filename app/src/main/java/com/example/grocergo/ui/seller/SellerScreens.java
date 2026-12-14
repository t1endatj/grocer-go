package com.example.grocergo.ui.seller;

import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.DemoStore;
import com.example.grocergo.DemoOrders;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MarketViews;
import com.example.grocergo.R;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.OrderPhotos;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntSupplier;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketData.StopState.ACCEPTED;
import static com.example.grocergo.MarketViews.*;

// dựng các màn xử lý đơn, tồn kho và đối soát của gian hàng
public final class SellerScreens {
    private final MarketViews ui;
    private final DemoStore data;
    private final DemoOrders orders;
    private final MainActivity app;
    private final String[] departments=Listing.departments();
    private final String[] standardUnits=Listing.units();
    private int editingListing=-1;

    public SellerScreens(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        orders=data.orders();
        this.app=app;
    }

    public int editingListing() { return editingListing; }
    public void setEditingListing(int id) { editingListing=id; }

    public void showOrders() {
        String shop=data.accounts().partnerName();
        ui.hero(get(app.screen(),R.id.hero),"Gian hàng",shop,"Chuẩn bị các món được phân cho sạp.",R.drawable.ic_shop);
        LinearLayout items=get(app.screen(),R.id.items);
        for(Order order:orders.history()) {
            List<Stop> stops=order.stops();
            for(int i=0;i<stops.size();i++) {
                int index=i;
                Stop stop=stops.get(i);
                if(!stop.shop.equals(shop)) continue;
                String status=order.stage()==Stage.PLACED?"Chờ phân đơn":stop.statusLabel();
                ui.link(items,"Đơn "+order.code(),status+" · "+stop.lineIndexes().size()+" dòng món",
                    R.drawable.ic_order,() -> app.openSellerStop(order.number(),index));
            }
        }
        if(items.getChildCount()==0) ui.note(ui.card(items),"Chưa có đơn được phân cho sạp này.");
        LinearLayout tools=get(app.screen(),R.id.tools);
        ui.heading(tools,"Quản lý gian hàng","",null);
        ui.link(tools,"Hồ sơ gian hàng","Xem và cập nhật thông tin sạp",R.drawable.ic_shop,() -> app.navigate(SELLER_PROFILE));
        ui.link(tools,"Danh mục và tồn kho","Thêm, sửa món hoặc cập nhật còn hàng",R.drawable.ic_list,() -> app.navigate(SELLER_CATALOG));
        ui.link(tools,"Tiền hàng và chi trả","Xem doanh thu và hoa hồng mẫu",R.drawable.ic_card,() -> app.navigate(SELLER_EARNINGS));
        ui.button(tools,"Đăng xuất",app::logout,true);
    }

    public void showStop(Order order,int index,boolean weighing) {
        Stop stop=order.stops().get(index);
        ui.hero(get(app.screen(),R.id.hero),"Đơn mẫu "+order.code(),stop.shop,stop.statusLabel()+" · "+order.window(),R.drawable.ic_shop);
        LinearLayout items=get(app.screen(),R.id.items),tools=get(app.screen(),R.id.tools);
        if(weighing && stop.state()==ACCEPTED) {
            weighForm(order,index,items,tools);
            return;
        }
        if(!weighing) ui.heading(items,"Đơn của sạp","",null);
        boolean ready=stop.isReady();
        for(int i:stop.lineIndexes()) {
            LinearLayout card=ui.card(items);
            ui.orderFood(card,order,i,ready);
            if(ready && !order.scalePhotos(i).isEmpty()) OrderPhotos.showList(ui,card,order.scalePhotos(i),"Ảnh đồng hồ cân");
            else if(ready && order.hasScalePhoto(i)) ui.badge(card,"Có ảnh cân mẫu");
            if(!weighing && order.stage()!=Stage.PLACED && order.canReportStock(index,i)) {
                ui.button(card,"Báo hết hàng",() -> {
                    app.reportOutOfStock(order,index,i);
                    app.navigate(SELLER);
                },true);
            }
        }
        switch(stop.state()) {
            case PENDING:
                if(order.stage()==Stage.PLACED) {
                    ui.button(tools,"Bắt đầu phân đơn mẫu",() -> { orders.startDispatch(order); app.refresh(); });
                } else {
                    ui.note(ui.card(tools),"Kiểm tra danh sách món rồi nhận đơn để bắt đầu cân.");
                    ui.button(tools,"Nhận đơn",() -> { orders.acceptStop(order,index); app.refresh(); });
                }
                break;
            case ACCEPTED:
                ui.button(tools,"Cân hàng",() -> app.navigate(SELLER_WEIGH));
                break;
            case READY: ui.note(ui.card(tools),"Đã chốt cân. Tài xế sẽ thấy món ở điểm lấy này."); break;
            case PICKED: ui.note(ui.card(tools),"Tài xế đã nhận đủ các món của sạp."); break;
        }
    }

    // gom dữ liệu cân từng món và kiểm tra điều kiện chốt cả đơn con
    private void weighForm(Order order,int stop,LinearLayout items,LinearLayout tools) {
        ui.button(tools,"Điền cân và giá mẫu",() -> { orders.fillSampleMeasurements(order,stop); app.refresh(); },true);
        LinearLayout footer=app.actionFooter();
        TextView holdNotice=ui.body(footer,"Tổng dự kiến vượt khoản tạm giữ mẫu. Chưa thể chốt đơn.");
        Button ready=ui.button(footer,"Đã chuẩn bị xong",() -> {
            if(orders.prepareStop(order,stop)) app.navigate(SELLER);
        });
        Runnable updateReady=() -> {
            visible(holdNotice,order.exceedsHold());
            ready.setEnabled(order.canReady(stop));
        };
        for(int index:order.stops().get(stop).lineIndexes()) {
            weighLine(ui.card(items),order,stop,index,updateReady);
        }
        updateReady.run();
    }

    // hiển thị ô cân, giá thực tế và ảnh theo loại món
    private void weighLine(LinearLayout card,Order order,int stop,int index,Runnable updateReady) {
        Line line=order.line(index);
        ui.food(card,line);
        int grams=order.weighedGrams(index);
        if(!line.fixedWeight()) {
            Field weight=ui.field(card,"Cân thực tế (g)",grams>0?String.valueOf(grams):"",
                InputType.TYPE_CLASS_NUMBER,6,false);
            showWeightHint(weight,line,grams);
            ui.watch(weight.entry,text -> {
                int value=number(text);
                orders.updateWeight(order,stop,index,value);
                showWeightHint(weight,line,value);
                updateReady.run();
            });
        }

        int enteredPrice=order.enteredPrice(index);
        Field price=ui.field(card,"Giá thực tế (đ)",enteredPrice>0?String.valueOf(enteredPrice):"",
            InputType.TYPE_CLASS_NUMBER,9,false);
        String hint=line.fixedWeight()?"Tổng tiền của số lượng đã đặt.":"Tổng tiền của cả phần đã cân.";
        price.helper(hint,false,ui.color(R.color.muted));
        ui.watch(price.entry,text -> {
            int amount=number(text);
            orders.updateActualPrice(order,stop,index,amount);
            boolean invalid=!text.isEmpty() && amount<=0;
            price.helper(invalid?"Nhập giá lớn hơn 0 đ.":hint,
                invalid,ui.color(R.color.muted));
            updateReady.run();
        });

        List<String> photos=order.scalePhotos(index);
        if(!line.fixedWeight() && photos.isEmpty()) ui.note(card,"Cần ảnh đồng hồ cân trước khi chốt món.");
        OrderPhotos.showList(ui,card,photos,"Ảnh đồng hồ cân");
        if(photos.isEmpty()) {
            ui.button(card,"Đính kèm ảnh đồng hồ cân",() -> app.chooseScalePhotos(index,true),true);
        } else {
            if(photos.size()<ImageCategory.SCALE.maxCount()) {
                ui.button(card,"Thêm ảnh đồng hồ cân ("+photos.size()+"/"+ImageCategory.SCALE.maxCount()+")",
                    () -> app.chooseScalePhotos(index,false),true);
            }
            ui.button(card,"Đổi ảnh đồng hồ cân",() -> app.chooseScalePhotos(index,true),true);
        }
    }

    private void showWeightHint(Field field,Line line,int grams) {
        boolean valid=line.validWeight(grams);
        String range=line.minWeight()+"–"+line.maxWeight()+" g";
        String detail;
        if(valid) detail="Giá tham khảo theo cân: "+money(line.priceAt(grams));
        else if(grams>0) detail="Cân lệch quá 10%. Cân lại trong khoảng "+range+".";
        else detail="Khoảng tự chốt: "+range+".";
        field.helper(detail,grams>0&&!valid,ui.color(R.color.muted));
    }

    public void showProfile() {
        String[] values=data.sellerProfile();
        ui.hero(get(app.screen(),R.id.hero),"Hồ sơ dùng thử",values[0],"Xác minh sạp mẫu đã hoàn tất.",R.drawable.ic_shop);
        ui.profileForm(get(app.screen(),R.id.items),new String[]{"Tên sạp","Chợ / số sạp"},values,
            orders.sellerRating(data.accounts().partnerName()),updated -> {
                data.saveSellerProfile(updated);
                app.back();
            });
    }

    public void showCatalog() {
        ui.button(get(app.screen(),R.id.tools),"Thêm món",() -> { editingListing=-1; app.navigate(SELLER_EDIT); });
        LinearLayout items=get(app.screen(),R.id.items);
        List<Listing> listings=data.sellerListings();
        if(listings.isEmpty()) ui.note(ui.card(items),"Sạp chưa có món nào trong danh mục.");
        for(Listing listing:listings) {
            LinearLayout card=ui.card(items);
            ui.title(card,listing.name());
            ui.note(card,departments[listing.department()]+" · "+money(listing.price())+" / "+listing.unit());
            LinearLayout row=ui.row(card,0);
            ui.smallAction(row,"Sửa",() -> { editingListing=listing.id; app.navigate(SELLER_EDIT); });
            ui.toggleButton(card,listing.isAvailable(),"Còn hàng · Đánh dấu hết","Hết hàng · Đánh dấu còn",available -> {
                data.setListingAvailability(listing,available);
            });
        }
    }

    public void showListingEditor() {
        Listing listing=data.listing(editingListing);
        ui.hero(get(app.screen(),R.id.hero),"Danh mục gian hàng",listing==null?"Thêm món":"Sửa món",
            "Cập nhật danh mục, giá và đơn vị bán.",R.drawable.ic_shop);
        LinearLayout card=ui.card(get(app.screen(),R.id.items));
        Field name=ui.field(card,"Tên món",listing==null?"":listing.name(),InputType.TYPE_CLASS_TEXT,50,false);
        ui.title(card,"Danh mục");
        IntSupplier department=ui.choiceButton(card,"Danh mục",departments,listing==null?0:listing.department());
        ui.title(card,"Đơn vị bán");
        String[] units=listingUnits(listing);
        int currentUnit=listing==null?0:Arrays.asList(units).indexOf(listing.unit());
        IntSupplier unit=ui.choiceButton(card,"Đơn vị bán",units,currentUnit);
        Field price=ui.field(card,"Giá mỗi đơn vị (đ)",listing==null?"":String.valueOf(listing.price()),InputType.TYPE_CLASS_NUMBER,7,false);
        Button save=ui.button(card,"Lưu món",() -> {
            if(data.saveListing(listing,name.value(),number(price.value()),department.getAsInt(),units[unit.getAsInt()])) {
                app.navigate(SELLER_CATALOG);
            } else name.entry.setError("Sạp đã có món này với cùng đơn vị bán.");
        });
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty()&&number(price.value())>0);
        ui.watch(name.entry,v -> validate.run());
        ui.watch(price.entry,v -> validate.run());
        validate.run();
    }

    private String[] listingUnits(Listing listing) {
        if(listing==null || Arrays.asList(standardUnits).contains(listing.unit())) return standardUnits;
        String[] units=Arrays.copyOf(standardUnits,standardUnits.length+1);
        units[units.length-1]=listing.unit();
        return units;
    }

    public void showEarnings() {
        String seller=data.accounts().partnerName();
        int count=0,gross=0;
        for(Order order:orders.history()) if(order.isDelivered()) {
            boolean hasSeller=false;
            for(int i=0;i<order.lineCount();i++) {
                if(order.isCancelledLine(i) || !seller.equals(order.assignedShop(i))) continue;
                hasSeller=true;
                gross+=order.actual(i);
            }
            if(hasSeller) count++;
        }
        int fee=gross/20;
        ui.hero(get(app.screen(),R.id.hero),"Đối soát mẫu",money(gross-fee),count+" đơn đã hoàn tất · Hoa hồng mẫu 5%",R.drawable.ic_card);
        LinearLayout card=ui.card(get(app.screen(),R.id.items));
        ui.title(card,"Theo gian hàng");
        if(count>0) ui.price(card,seller,gross,false);
        ui.divider(card); ui.price(card,"Hoa hồng",fee,false); ui.price(card,"Dự kiến chi trả",gross-fee,true);
    }
}
