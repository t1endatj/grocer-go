package com.example.grocergo;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntSupplier;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketViews.*;
import static com.example.grocergo.MainActivity.Page.*;

final class OperatorScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;
    OperatorScreens(MainActivity app) { this.app=app; ui=app.ui; data=app.data; }

    void seller() {
        Order order=app.order();
        ui.hero(app.slot(R.id.hero),"Gian hàng",order.code(),"Mỗi sạp chuẩn bị phần hàng được giao.",R.drawable.ic_shop);
        LinearLayout items=app.slot(R.id.items);
        for(int i=0;i<order.stops.size();i++) {
            int index=i;
            Stop stop=order.stops.get(i);
            ui.link(items,stop.shop,stop.state.label+" · "+stop.lines.size()+" dòng món",R.drawable.ic_order,() -> {
                app.stopIndex=index; app.navigate(SELLER_DETAIL);
            });
        }
        LinearLayout tools=app.slot(R.id.tools);
        ui.heading(tools,"Quản lý gian hàng","",null);
        ui.link(tools,"Hồ sơ và giờ bán","Xác minh sạp và cấu hình giờ chuẩn bị",R.drawable.ic_shop,() -> app.navigate(SELLER_PROFILE));
        ui.link(tools,"Danh mục và tồn kho","Thêm, sửa món hoặc cập nhật còn hàng",R.drawable.ic_list,() -> app.navigate(SELLER_CATALOG));
        ui.link(tools,"Tiền hàng và chi trả","Xem doanh thu và hoa hồng mẫu",R.drawable.ic_card,() -> app.navigate(SELLER_EARNINGS));
    }

    void sellerDetail(boolean weighing) {
        Order order=app.order();
        final int index=app.stopIndex;
        Stop stop=order.stops.get(index);
        ui.hero(app.slot(R.id.hero),"Đơn mẫu "+order.code(),stop.shop,stop.state.label+" · "+order.window(),R.drawable.ic_shop);
        LinearLayout items=app.slot(R.id.items),tools=app.slot(R.id.tools);
        if(!weighing) ui.heading(items,"Đơn của sạp","",null);
        for(int i:stop.lines) {
            LinearLayout card=ui.card(items);
            ui.food(card,order.lines.get(i),stop.state.ready()?order.weights[i]:0);
            if(order.proofs[i] && stop.state.ready()) ui.badge(card,"Có ảnh cân mẫu");
            if(!weighing && order.canReportStock(index,i)) {
                ui.button(card,"Báo hết hàng",() -> {
                    order.reportStock(index,i);
                    data.save();
                    app.navigate(SELLER);
                },true);
            }
        }
        switch(stop.state) {
            case PENDING:
                ui.note(ui.card(tools),"Kiểm tra danh sách món rồi nhận đơn để bắt đầu cân.");
                ui.button(tools,"Nhận đơn",() -> { order.accept(index); app.changed(); });
                break;
            case ACCEPTED:
                if(weighing) {
                    items.removeAllViews();
                    weighForm(order,index,items,tools);
                } else {
                    ui.button(tools,"Cân hàng",() -> app.navigate(SELLER_WEIGH));
                }
                break;
            case READY: ui.note(ui.card(tools),"Đã chốt cân. Tài xế sẽ thấy món ở điểm lấy này."); break;
            case PICKED: ui.note(ui.card(tools),"Tài xế đã nhận đủ các món của sạp."); break;
        }
    }

    private void weighForm(Order order,int stop,LinearLayout items,LinearLayout tools) {
        ui.button(tools,"Điền cân mẫu",() -> { order.sampleWeights(stop); app.changed(); },true);
        LinearLayout footer=app.actionFooter();
        TextView holdNotice=ui.body(footer,"Tổng dự kiến vượt khoản tạm giữ mẫu. Chưa thể chốt đơn.");
        Button ready=ui.button(footer,"Báo sẵn sàng lấy",() -> {
            if(order.canReady(stop)) {
                order.markReady(stop);
                data.save();
                app.navigate(SELLER);
            }
        });
        Runnable updateReady=() -> {
            visible(holdNotice,order.exceedsHold());
            ready.setEnabled(order.canReady(stop));
        };
        for(int index:order.stops.get(stop).lines) {
            Line line=order.lines.get(index);
            LinearLayout card=ui.card(items);
            ui.food(card,line,0);
            Field field=ui.field(card,"Cân thực tế (g)",order.weights[index]>0?String.valueOf(order.weights[index]):"",
                InputType.TYPE_CLASS_NUMBER,6,false);
            Runnable hint=() -> {
                int grams=order.weights[index];
                boolean valid=line.validWeight(grams);
                String range=line.minWeight()+"–"+line.maxWeight()+" g";
                String detail;
                if(valid) detail="Tiền theo cân: "+money(line.priceAt(grams));
                else if(line.minWeight()==line.maxWeight()) detail="Hàng đóng gói: nhập "+line.minWeight()+" g.";
                else if(grams>0) detail="Cân lệch quá 10% · Chờ xử lý. Khoảng tự chốt: "+range+".";
                else detail="Khoảng tự chốt: "+range+".";
                field.helper(detail,grams>0&&!valid,ui.color(R.color.muted));
            };
            hint.run();
            ui.watch(field.entry,text -> {
                order.weigh(stop,index,number(text));
                data.save();
                hint.run();
                updateReady.run();
            });
            ui.photoButton(card,"ảnh cân mẫu",order.proofs[index],attached -> {
                order.proofs[index]=attached;
                data.save();
            });
        }
        updateReady.run();
    }

    void profile(boolean seller) {
        String[] values=seller?data.sellerProfile:data.driverProfile;
        String[] names=seller?new String[]{"Tên sạp","Chợ / số sạp","Giờ chốt đơn","Giờ chuẩn bị xong"}
            :new String[]{"Tên tài xế","Biển số","Phương tiện"};
        ui.hero(app.slot(R.id.hero),"Hồ sơ dùng thử",values[0],seller?"Xác minh sạp mẫu đã hoàn tất."
            :"Đã xác minh giấy tờ và ký quỹ mẫu.",seller?R.drawable.ic_shop:R.drawable.ic_truck);
        LinearLayout card=ui.card(app.slot(R.id.items));
        Field[] fields=new Field[values.length];
        for(int i=0;i<fields.length;i++) fields[i]=ui.field(card,names[i],values[i],InputType.TYPE_CLASS_TEXT,50,false);
        Button save=ui.button(card,"Lưu hồ sơ",() -> {
            for(int i=0;i<fields.length;i++) values[i]=fields[i].value();
            data.save(); app.back();
        });
        Runnable validate=() -> {
            boolean valid=true;
            for(Field field:fields) valid &= !field.value().isEmpty();
            save.setEnabled(valid);
        };
        for(Field field:fields) ui.watch(field.entry,v -> validate.run());
        validate.run();
    }

    void catalog() {
        ui.button(app.slot(R.id.tools),"Thêm món",() -> { app.editingListing=-1; app.navigate(SELLER_EDIT); });
        LinearLayout items=app.slot(R.id.items);
        for(Listing listing:data.listings) {
            LinearLayout card=ui.card(items);
            ui.title(card,listing.name);
            ui.note(card,money(listing.price)+" / "+weight(listing.grams));
            if(!listing.prep.isEmpty()) ui.note(card,"Sơ chế: "+listing.prep);
            LinearLayout row=ui.row(card,0);
            ui.smallAction(row,"Sửa",() -> { app.editingListing=listing.id; app.navigate(SELLER_EDIT); });
            ui.smallAction(row,listing.available?"Còn hàng · Tắt":"Hết hàng · Bật",() -> {
                listing.available=!listing.available; app.changed();
            });
        }
    }

    void editListing() {
        Listing listing=data.listing(app.editingListing);
        ui.hero(app.slot(R.id.hero),"Danh mục gian hàng",listing==null?"Thêm món":"Sửa món",
            "Cập nhật giá, khối lượng mỗi phần và tùy chọn sơ chế.",R.drawable.ic_shop);
        LinearLayout card=ui.card(app.slot(R.id.items));
        Field name=ui.field(card,"Tên món",listing==null?"":listing.name,InputType.TYPE_CLASS_TEXT,50,false);
        Field price=ui.field(card,"Giá (đ)",listing==null?"":String.valueOf(listing.price),InputType.TYPE_CLASS_NUMBER,7,false);
        Field weight=ui.field(card,"Khối lượng mỗi phần (g)",listing==null?"":String.valueOf(listing.grams),InputType.TYPE_CLASS_NUMBER,5,false);
        Field prep=ui.field(card,"Tùy chọn sơ chế",listing==null?"":listing.prep,InputType.TYPE_CLASS_TEXT,150,false);
        Button save=ui.button(card,"Lưu món",() -> {
            int grams=number(weight.value()), amount=number(price.value());
            if(listing==null) {
                int id=0; for(Listing entry:data.listings) id=Math.max(id,entry.id);
                data.listings.add(new Listing(id+1,name.value(),amount,grams,prep.value(),true));
            } else {
                listing.name=name.value(); listing.price=amount; listing.grams=grams; listing.prep=prep.value();
            }
            data.save(); app.navigate(SELLER_CATALOG);
        });
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty()&&number(price.value())>0&&number(weight.value())>0);
        for(Field field:new Field[]{name,price,weight}) ui.watch(field.entry,v -> validate.run());
        validate.run();
    }

    void earnings() {
        Map<String,Integer> totals=new LinkedHashMap<>();
        int count=0,gross=0;
        for(Order order:data.orders) if(order.delivered) {
            count++;
            for(int i=0;i<order.lines.size();i++) {
                if(order.cancelledLines[i]) continue;
                int price=order.actual(i);
                gross+=price;
                String shop=order.assignedShops[i];
                totals.put(shop,totals.getOrDefault(shop,0)+price);
            }
        }
        int fee=gross/20;
        ui.hero(app.slot(R.id.hero),"Đối soát mẫu",money(gross-fee),count+" đơn đã hoàn tất · Hoa hồng mẫu 5%",R.drawable.ic_card);
        LinearLayout card=ui.card(app.slot(R.id.items));
        ui.title(card,"Theo gian hàng");
        for(Map.Entry<String,Integer> entry:totals.entrySet()) ui.price(card,entry.getKey(),entry.getValue(),false);
        ui.divider(card); ui.price(card,"Hoa hồng",fee,false); ui.price(card,"Dự kiến chi trả",gross-fee,true);
    }

    void driver() {
        Order order=app.order();
        String heading=order.allReady()&&!order.claimed?"Có chuyến mới":order.stage().title;
        ui.hero(app.slot(R.id.hero),"Chuyến "+order.code(),heading,
            order.readyCount()+"/"+order.stops.size()+" sạp đã chuẩn bị xong",R.drawable.ic_truck);
        LinearLayout list=ui.card(app.slot(R.id.items));
        if(!order.dispatchDriver.isEmpty()) ui.note(list,"Tài xế phụ trách: "+order.dispatchDriver);
        if(order.parkingAllowance()>0) ui.price(list,"Hỗ trợ gửi xe",order.parkingAllowance(),false);
        if(order.claimed) ui.button(list,"Mở tuyến giao",() -> app.navigate(DRIVER_ROUTE));
        else if(order.stage()!=Stage.CANCELLED)
            ui.button(list,"Nhận chuyến",() -> {
                order.claim();
                if(order.claimed && order.dispatchDriver.isEmpty()) order.dispatchDriver=data.driverProfile[0];
                data.save(); app.navigate(DRIVER_ROUTE);
            }).setEnabled(order.allReady());
        LinearLayout tools=app.slot(R.id.tools);
        ui.link(tools,"Hồ sơ tài xế","Giấy tờ, phương tiện và ký quỹ mẫu",R.drawable.ic_user,() -> app.navigate(DRIVER_PROFILE));
        ui.link(tools,"Lịch sử và thu nhập","Xem các chuyến đã bàn giao",R.drawable.ic_clock,() -> app.navigate(DRIVER_HISTORY));
    }

    void route() {
        Order order=app.order();
        Stage stage=order.stage();
        Quote quote=order.currentQuote();
        ui.hero(app.slot(R.id.hero),"Chuyến "+order.code(),stage.title,quote.route()+" · "+order.window(),R.drawable.ic_truck);
        LinearLayout tools=app.slot(R.id.tools),items=app.slot(R.id.items);
        if(stage==Stage.DELIVERING || stage==Stage.DELIVERED)
            ui.link(tools,"Bàn giao",order.address.street,R.drawable.ic_pin,() -> app.navigate(DRIVER_HANDOFF));
        if(order.claimed&&!order.delivered)
            ui.link(tools,"Báo sự cố","Gửi thông tin cho khách hàng",R.drawable.ic_chat,() -> app.navigate(DRIVER_INCIDENT));
        ui.heading(items,"Điểm lấy hàng · "+order.pickedCount()+"/"+order.stops.size(),"",null);
        for(int i=0;i<order.stops.size();i++) {
            int index=i;
            Stop stop=order.stops.get(i);
            LinearLayout card=ui.card(items);
            ui.title(card,"Điểm "+(i+1)+" · "+stop.shop);
            ui.badge(card,stop.state.label);
            for(int line:stop.lines) ui.food(card,order.lines.get(line),stop.state.ready()?order.weights[line]:0);
            if(stage==Stage.COLLECTING&&i==order.nextPickup()) {
                ui.button(card,"Xác nhận đã lấy đủ hàng",() -> {
                    order.pickup(index); data.save();
                    if(order.stage()==Stage.DELIVERING) app.render(0); else app.refresh();
                });
            }
        }
    }

    void handoff() {
        Order order=app.order();
        ui.hero(app.slot(R.id.hero),"Chuyến "+order.code(),order.delivered?"Đã giao hàng":"Giao đến khách",order.window(),R.drawable.ic_truck);
        LinearLayout card=ui.card(app.slot(R.id.items));
        ui.title(card,order.address.street);
        if(order.delivered) { ui.badge(card,"Đã xác nhận bàn giao"); return; }
        Field code=ui.field(card,"Mã giao mẫu","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD,4,false);
        Button confirm=ui.button(card,"Xác nhận đã giao",() -> { order.handoff(code.value()); app.changed(); });
        confirm.setEnabled(false);
        code.helper("Xem mã ở tab Khách hàng của cùng đơn.",false,ui.color(R.color.muted));
        ui.watch(code.entry,value -> {
            boolean valid=order.otp().equals(value);
            confirm.setEnabled(valid);
            boolean invalid=value.length()==4&&!valid;
            code.helper(invalid?"Mã giao chưa đúng.":"Xem mã ở tab Khách hàng của cùng đơn.",invalid,ui.color(R.color.muted));
        });
    }

    void driverIncident() {
        Order order=app.order();
        ui.hero(app.slot(R.id.hero),"Chuyến "+order.code(),"Thông báo cho khách","Mô tả sự cố tại điểm lấy hoặc trên tuyến giao.",R.drawable.ic_chat);
        LinearLayout card=ui.card(app.slot(R.id.items));
        if(!order.incident.isEmpty()) {
            ui.title(card,"Đã gửi"); ui.body(card,order.incident);
            if(order.incidentPhoto) ui.badge(card,"Có ảnh sự cố mẫu");
            ui.note(card,order.reply.isEmpty()?"Đang chờ khách phản hồi.":order.reply);
            return;
        }
        String[] options={"Thiếu món","Hàng lỗi","Sạp chậm"};
        boolean[] photo={false};
        IntSupplier reason=ui.choiceButton(card,"Loại sự cố",options);
        Field detail=ui.field(card,"Mô tả sự cố","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE,160,true);
        ui.photoButton(card,"ảnh mẫu",false,attached -> photo[0]=attached);
        Button send=ui.button(card,"Gửi báo cáo mẫu",() -> {
            order.incident=options[reason.getAsInt()]+" · "+detail.value(); order.incidentPhoto=photo[0]; app.changed();
        });
        send.setEnabled(false);
        ui.watch(detail.entry,value -> send.setEnabled(!detail.value().isEmpty()));
    }

    void history() {
        int count=0,sum=0;
        for(Order order:data.orders) if(order.delivered) { count++; sum+=order.currentQuote().delivery+order.parkingAllowance(); }
        ui.hero(app.slot(R.id.hero),"Thu nhập chuyến mẫu",money(sum),count+" chuyến đã giao · Gồm hỗ trợ gửi xe",R.drawable.ic_card);
        LinearLayout items=app.slot(R.id.items);
        for(Order order:data.orders) if(order.delivered)
            ui.link(items,"Chuyến "+order.code(),order.address.name+" · Đã giao",R.drawable.ic_truck,
                () -> app.openOrder(order.number,DRIVER_ROUTE));
    }
}
