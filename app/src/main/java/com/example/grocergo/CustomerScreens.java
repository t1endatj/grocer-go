package com.example.grocergo;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketViews.*;
import static com.example.grocergo.MainActivity.Page.*;

final class CustomerScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;
    CustomerScreens(MainActivity app) { this.app=app; ui=app.ui; data=app.data; }

    void orders() {
        ui.choices(app.slot(R.id.filters),new String[]{"Tất cả","Đang xử lý","Đã giao","Đã hủy"},app.orderFilter,index -> {
            app.orderFilter=index; app.refresh();
        });
        LinearLayout items=app.slot(R.id.items);
        for(Order order:data.orders) {
            boolean cancelled=order.stage()==Stage.CANCELLED;
            if(app.orderFilter==1 && (order.delivered || cancelled)) continue;
            if(app.orderFilter==2 && !order.delivered) continue;
            if(app.orderFilter==3 && !cancelled) continue;
            int activeLines=0;
            for(Stop stop:order.stops) activeLines+=stop.lines.size();
            String summary=cancelled?"Đã hủy · Không thu tiền":
                order.stage().label+" · "+activeLines+" dòng món · "+money(order.total());
            ui.link(items,"Đơn "+order.code(),summary,R.drawable.ic_order,() -> app.openOrder(order.number,TRACKING));
        }
        if(items.getChildCount()==0) {
            ui.note(ui.card(items),"Chưa có đơn phù hợp.");
            ui.button(items,"Đi chợ",() -> app.shop(false));
        }
    }

    void tracking() {
        Order order=app.order();
        Stage stage=order.stage();
        showOrderProgress(order,stage);
        if(stage!=Stage.CANCELLED) showShipment(order,stage);
        showTrackingActions(order,stage);
        showTrackedItems(order,stage);

        LinearLayout totals=ui.card(app.slot(R.id.totals));
        if(stage==Stage.CANCELLED) {
            ui.price(totals,"Tổng thực thu mẫu",0,true);
            ui.price(totals,"Giải phóng tạm giữ",order.hold(),false);
        } else {
            ui.price(totals,order.allReady()?"Tổng sau cân":"Tổng ước tính",order.total(),true);
            if(!order.allReady() && order.exceedsHold()) {
                ui.note(totals,"Tổng dự kiến vượt khoản tạm giữ mẫu. Đơn đang chờ xử lý.");
            }
            ui.note(totals,"Nếu hết hàng: "+STOCK[order.stock]+".");
        }
    }

    private void showOrderProgress(Order order,Stage stage) {
        boolean awaiting=order.allReady()&&!order.claimed;
        LinearLayout progress=app.slot(R.id.progress);
        ui.hero(progress,"Đơn mẫu "+order.code(),awaiting?"Chờ tài xế nhận chuyến":stage.title,
            awaiting?"Các sạp đã cân và chuẩn bị xong tất cả món.":stage.detail,R.drawable.market_basket);
        if(stage!=Stage.CANCELLED) {
            LinearLayout steps=ui.row(ui.card(progress),0);
            int[] icons={R.drawable.ic_order,R.drawable.ic_shop,R.drawable.ic_cart,R.drawable.ic_truck,R.drawable.ic_check};
            for(Stage step:Stage.values()) {
                if(step==Stage.CANCELLED) continue;
                View tab=ui.inflate(R.layout.view_tab,steps);
                text(tab,R.id.label,step.label);
                ImageView glyph=get(tab,R.id.glyph);
                glyph.setImageResource(icons[step.ordinal()]);
                if(step.ordinal()<=stage.ordinal()) {
                    tab.setBackgroundResource(R.drawable.bg_forest_pill);
                    ui.tint(glyph,Color.WHITE);
                    MarketViews.<TextView>get(tab,R.id.label).setTextColor(Color.WHITE);
                }
                steps.addView(tab);
            }
        }
    }

    private void showShipment(Order order,Stage stage) {
        LinearLayout delivery=ui.card(app.slot(R.id.shipment));
        ui.title(delivery,"Giao đến");
        ui.body(delivery,order.address.street);
        String stops=stage==Stage.COLLECTING || stage==Stage.DELIVERING?
            "Đã lấy "+order.pickedCount()+"/"+order.stops.size()+" sạp":order.stops.size()+" điểm lấy";
        ui.note(delivery,order.window()+" · "+stops);
        if(!order.dispatchDriver.isEmpty()) ui.note(delivery,"Tài xế: "+order.dispatchDriver);
        if(stage==Stage.DELIVERING) ui.line(delivery,"Mã giao mẫu",order.otp(),true);
    }

    private void showTrackingActions(Order order,Stage stage) {
        LinearLayout tools=app.slot(R.id.tools);
        if((!order.delivered && stage!=Stage.CANCELLED) || !order.incident.isEmpty()) ui.link(tools,"Xử lý sự cố",
            order.incident.isEmpty()?"Chưa có báo cáo từ tài xế":"Xem thông tin tài xế gửi",R.drawable.ic_chat,() -> app.navigate(INCIDENT));
        if(order.delivered) {
            ui.link(tools,"Mua lại","Chọn món từ đơn này để thêm vào giỏ",R.drawable.ic_cart,() -> reorder(order));
            ui.link(tools,"Biên nhận","Tiền hàng sau cân, phí giao và khoản tạm giữ",R.drawable.ic_order,() -> app.navigate(RECEIPT));
            ui.link(tools,"Khiếu nại","Gửi thông tin và ảnh mẫu khi có vấn đề",R.drawable.ic_chat,() -> app.navigate(COMPLAINT));
            ui.link(tools,"Đánh giá","Chấm điểm từng sạp và tài xế",R.drawable.ic_star,() -> app.navigate(REVIEW));
        } else if(stage==Stage.CANCELLED) {
            ui.link(tools,"Đối chiếu khoản tạm giữ","Xem số tiền được giải phóng khi đơn hủy",
                R.drawable.ic_order,() -> app.navigate(RECEIPT));
        }
    }

    private void showTrackedItems(Order order,Stage stage) {
        LinearLayout items=app.slot(R.id.items);
        ui.heading(items,"Từng món trong đơn","",null);
        for(Stop stop:order.stops) {
            LinearLayout card=ui.card(items);
            ui.title(card,stop.shop);
            ui.badge(card,order.delivered?"Đã giao":stage==Stage.DELIVERING?"Đang giao":stop.state.label);
            for(int index:stop.lines) {
                if(index!=stop.lines.get(0)) ui.divider(card);
                Line line=order.lines.get(index);
                if(line.minWeight()==line.maxWeight()) {
                    ui.food(card,line,stop.state.ready()?order.weights[index]:0);
                    if(stop.state.ready()&&order.proofs[index]) ui.badge(card,"Có ảnh cân mẫu");
                } else {
                    int grams=order.weights[index];
                    boolean published=stop.state.ready();
                    String status="";
                    if(published) status=line.validWeight(grams)?"Trong mức tự duyệt":"Số cân đã chốt";
                    else if(grams>0 && !line.validWeight(grams)) status="Cân lệch quá 10% · Chờ xử lý";
                    weightComparison(card,order,index,published?grams:0,status);
                }
                if(order.changedShop(index)) ui.note(card,"Đã chuyển sạp cho "+line.product().name);
            }
        }
        showDroppedItems(items,order);
    }

    private void showDroppedItems(LinearLayout items,Order order) {
        LinearLayout dropped=null;
        for(int i=0;i<order.lines.size();i++) {
            if(!order.cancelledLines[i]) continue;
            if(dropped==null) {
                dropped=ui.card(items);
                ui.title(dropped,"Món đã bỏ do hết hàng");
            }
            Line line=order.lines.get(i);
            ui.body(dropped,line.product().name+" · "+line.describe(0));
        }
    }

    private void weightComparison(LinearLayout target,Order order,int index,int grams,String status) {
        Line line=order.lines.get(index);
        Product item=line.product();
        boolean weighed=grams>0;
        View comparison=ui.inflate(R.layout.view_weight_comparison,target);
        MarketViews.<ImageView>get(comparison,R.id.photo).setImageResource(item.image);
        text(comparison,R.id.label,item.name);
        text(comparison,R.id.note,item.preparation[line.prep]);
        visible(get(comparison,R.id.note),item.preparation.length>1);
        text(comparison,R.id.ordered_weight,weight(line.grams()));
        text(comparison,R.id.ordered_amount,money(line.price()));
        text(comparison,R.id.weighed_weight,weighed?weight(grams):"Chờ sạp chốt");
        visible(get(comparison,R.id.weighed_amount),weighed);
        visible(get(comparison,R.id.weight_difference),weighed);
        if(weighed) {
            int actual=line.priceAt(grams);
            int weightChange=grams-line.grams();
            int priceChange=actual-line.price();
            String weightText=weightChange==0?"Giữ nguyên khối lượng":
                (weightChange>0?"Tăng ":"Giảm ")+weight(Math.abs(weightChange));
            String priceText=priceChange==0?"Giữ nguyên giá":
                "Chênh "+(priceChange>0?"+":"−")+money(Math.abs(priceChange));
            text(comparison,R.id.weighed_amount,money(actual));
            text(comparison,R.id.weight_difference,weightText+" · "+priceText);
        }
        text(comparison,R.id.weight_status,weighed && order.proofs[index]?status+" · Có ảnh cân mẫu":status);
        visible(get(comparison,R.id.weight_status),!status.isEmpty());
        ui.append(target,comparison,10);
    }

    void receipt() {
        Order order=app.order();
        Quote quote=order.currentQuote();
        int total=order.total();
        boolean cancelled=order.stage()==Stage.CANCELLED;
        LinearLayout hero=app.slot(R.id.hero);
        ui.hero(hero,"Biên nhận "+order.code(),cancelled?"Đơn hủy · Không thu tiền":money(total),
            cancelled?"Toàn bộ khoản tạm giữ mẫu được giải phóng.":"Thanh toán mẫu bằng "+PAYMENT[order.payment]+".",
            R.drawable.ic_order);
        if(order.delivered) ui.button(hero,"Mua lại",() -> reorder(order),true);
        LinearLayout items=app.slot(R.id.items);
        if(!cancelled) showReceiptItems(ui.card(items),order);
        showDroppedItems(items,order);

        LinearLayout totals=ui.card(app.slot(R.id.totals));
        if(!cancelled) {
            ui.price(totals,"Tiền hàng và sơ chế",total-quote.delivery,false);
            ui.price(totals,"Phí giao",quote.delivery,false);
            ui.divider(totals);
        }
        ui.price(totals,"Tổng thực thu mẫu",total,true);
        if(order.refundAmount>0) {
            ui.price(totals,"Đã duyệt hoàn mẫu",order.refundAmount,false);
            ui.price(totals,"Còn lại sau hoàn",total-order.refundAmount,true);
        }
        ui.price(totals,"Khoản tạm giữ mẫu",order.hold(),false);
        ui.price(totals,"Giải phóng tạm giữ",Math.max(0,order.hold()-total),false);
    }

    private void showReceiptItems(LinearLayout items,Order order) {
        ui.title(items,"Tiền hàng sau cân");
        boolean first=true;
        for(int i=0;i<order.lines.size();i++) {
            if(order.cancelledLines[i]) continue;
            if(!first) ui.divider(items);
            first=false;
            Line line=order.lines.get(i);
            if(line.minWeight()==line.maxWeight()) ui.food(items,line,order.weights[i]);
            else weightComparison(items,order,i,order.weights[i],"Đã đối chiếu sau cân");
        }
    }

    private void reorder(Order order) {
        View panel=ui.inflate(R.layout.view_reorder,null);
        text(panel,R.id.reorder_order,"Đơn "+order.code()+" · Giá danh mục hiện tại");
        LinearLayout items=get(panel,R.id.reorder_items);
        Button add=get(panel,R.id.reorder_add);
        List<Line> selected=new ArrayList<>();
        Runnable update=() -> updateReorderSummary(panel,add,selected);
        for(int i=0;i<order.lines.size();i++) {
            if(order.cancelledLines[i]) continue;
            ui.listRow(items,reorderRow(items,order.lines.get(i),selected,update));
        }
        if(items.getChildCount()==0) ui.note(items,"Đơn này không có món đã giao để mua lại.");
        update.run();
        Dialog dialog=ui.showBottomSheet(panel,"Mua lại đơn "+order.code());
        get(panel,R.id.reorder_close).setOnClickListener(v -> dialog.dismiss());
        add.setOnClickListener(v -> {
            int added=data.addAll(selected);
            dialog.dismiss();
            if(added>0) app.cart();
        });
    }

    private View reorderRow(LinearLayout items,Line original,List<Line> selected,Runnable update) {
        int quantity=Math.min(original.quantity,data.cartRoom(original.productId,original.prep));
        boolean canAdd=quantity>0;
        Line choice=canAdd?new Line(original.productId,original.prep,quantity):original;
        View row=ui.inflate(R.layout.view_reorder_item,items);
        LinearLayout detail=get(row,R.id.reorder_item_detail);
        ui.food(detail,choice,0);

        String limit=canAdd?(quantity<original.quantity?"Giỏ còn chỗ cho "+weight(choice.grams())+".":""):
            "Giỏ đã đủ số lượng cho món này.";
        if(!limit.isEmpty()) ui.note(detail,limit);
        CheckBox check=get(row,R.id.reorder_selected);
        check.setContentDescription(choice.product().name+", "+choice.describe(0)+", "+money(choice.price())+
            (limit.isEmpty()?"":". "+limit));
        check.setEnabled(canAdd);
        if(canAdd) {
            selected.add(choice);
            check.setChecked(true);
            check.setOnCheckedChangeListener((button,checked) -> {
                if(checked) selected.add(choice);
                else selected.remove(choice);
                update.run();
            });
            row.setOnClickListener(v -> check.toggle());
        }
        return row;
    }

    private void updateReorderSummary(View panel,Button add,List<Line> selected) {
        int total=0;
        for(Line line:selected) total+=line.price();
        text(panel,R.id.reorder_total,"Tiền món và sơ chế · "+money(total));
        add.setEnabled(!selected.isEmpty());
        add.setText(selected.isEmpty()?"Thêm vào giỏ":"Thêm "+selected.size()+" món vào giỏ");
    }

    void incident() {
        Order order=app.order();
        LinearLayout card=ui.card(app.slot(R.id.items));
        if(order.incident.isEmpty()) {
            ui.title(card,"Chưa có sự cố"); ui.note(card,"Thông tin tài xế gửi sẽ xuất hiện ở đây.");
            return;
        }
        ui.hero(app.slot(R.id.hero),"Đơn "+order.code(),"Tài xế báo sự cố",order.incident,R.drawable.ic_chat);
        if(order.incidentPhoto) ui.badge(card,"Đã đính kèm ảnh sự cố mẫu");
        if(!order.reply.isEmpty()) { ui.title(card,"Đã phản hồi"); ui.note(card,order.reply); return; }
        ui.title(card,"Trao đổi với tài xế");
        ui.button(card,"Mở cuộc gọi mẫu",() -> new android.app.AlertDialog.Builder(app)
            .setTitle("Cuộc gọi ẩn số mẫu").setMessage("Tài xế · "+order.incident)
            .setPositiveButton("Kết thúc cuộc gọi",null).show(),true);
        ui.button(card,"Bỏ món gặp sự cố",() -> { order.reply="Bỏ món gặp sự cố"; app.changed(); });
        ui.button(card,"Tiếp tục theo phương án đã đặt",() -> { order.reply="Tiếp tục theo phương án đã đặt"; app.changed(); },true);
    }

    void account() {
        boolean guest=data.phone.isEmpty();
        text(app.screen,R.id.account_name,guest?"Khách dùng thử":data.phone);
        text(app.screen,R.id.account_status,guest?"Bạn có thể đi chợ trước khi đăng nhập.":
            data.isAdmin()?"Quản trị viên mẫu":"Đã đăng nhập");
        View signIn=get(app.screen,R.id.account_sign_in);
        visible(signIn,guest);
        signIn.setOnClickListener(v -> app.customerLogin());
        View logout=get(app.screen,R.id.account_logout);
        visible(logout,!guest);
        logout.setOnClickListener(v -> app.logout());

        LinearLayout links=app.slot(R.id.account_links);
        ui.listLink(links,"Đơn hàng","Theo dõi đơn và xem biên nhận",R.drawable.ic_order,app::orders);
        ui.listLink(links,"Địa chỉ giao hàng","Quản lý nơi nhận hàng",R.drawable.ic_pin,app::addresses);
        ui.listLink(links,"Món đã lưu","Xem các món đã đánh dấu yêu thích",R.drawable.ic_heart,() -> app.shop(true));
        ui.listLink(links,"Ví và thanh toán","Chọn phương thức thanh toán mẫu",R.drawable.ic_card,app::wallet);

        LinearLayout pinned=app.slot(R.id.account_pinned_shops);
        LinearLayout available=app.slot(R.id.account_available_shops);
        for(String shop:shops()) {
            boolean saved=data.pinned.contains(shop);
            shopPinRow(saved?pinned:available,shop,saved);
        }
        boolean hasPinned=pinned.getChildCount()>0;
        visible(pinned,hasPinned);
        visible(get(app.screen,R.id.account_empty_pins),!hasPinned);
        boolean hasAvailable=available.getChildCount()>0;
        visible(available,hasAvailable);
        visible(get(app.screen,R.id.account_available_title),hasAvailable);

        LinearLayout settings=app.slot(R.id.account_settings);
        ui.listLink(settings,"Giới thiệu ứng dụng","Xem lại phần mở đầu",R.drawable.ic_leaf,app::startIntro);
        if(data.isAdmin()) {
            ui.listLink(settings,"Mở trang quản trị","Công cụ vận hành mẫu",R.drawable.ic_user,() -> app.navigate(ADMIN_ORDERS));
        } else {
            ui.listLink(settings,"Đăng nhập quản trị mẫu","Dành cho tài khoản quản trị",R.drawable.ic_user,app::adminLogin);
        }
    }

    private void shopPinRow(LinearLayout target,String shop,boolean pinned) {
        View row=ui.inflate(R.layout.view_shop_pin,target);
        text(row,R.id.label,shop);
        Button button=get(row,R.id.action);
        String action=pinned?"Bỏ ghim":"Ghim";
        button.setText(action);
        button.setContentDescription(action+" "+shop);
        if(pinned) {
            button.setBackgroundResource(R.drawable.bg_button);
            button.setTextColor(Color.WHITE);
            button.setCompoundDrawableTintList(ColorStateList.valueOf(Color.WHITE));
        }
        button.setOnClickListener(v -> {
            app.togglePin(shop);
            Toast.makeText(app,(pinned?"Đã bỏ ghim ":"Đã ghim ")+shop,Toast.LENGTH_SHORT).show();
        });
        ui.listRow(target,row);
    }

    void addresses() {
        LinearLayout items=app.slot(R.id.items);
        for(int i=0;i<data.addresses.size();i++) {
            final int index=i;
            Address address=data.addresses.get(i);
            LinearLayout card=ui.card(items);
            ui.title(card,address.name);
            ui.note(card,address.street);
            if(index==data.address) ui.badge(card,"Mặc định");
            LinearLayout row=ui.row(card,4);
            ui.smallAction(row,"Sửa",() -> { app.editingAddress=index; app.refresh(); focusAddressForm(); });
            if(index!=data.address) ui.smallAction(row,"Chọn địa chỉ này",() -> { data.address=index; app.changed(); });
        }
        LinearLayout tools=app.slot(R.id.tools);
        if(app.editingAddress==-2) {
            ui.button(tools,"Thêm địa chỉ",() -> { app.editingAddress=-1; app.refresh(); focusAddressForm(); });
            return;
        }
        Address address=app.editingAddress>=0?data.addresses.get(app.editingAddress):null;
        LinearLayout form=ui.card(tools);
        ui.title(form,address==null?"Địa chỉ mới":"Sửa địa chỉ");
        Field name=ui.field(form,"Tên gợi nhớ",address==null?"":address.name,InputType.TYPE_CLASS_TEXT,32,false);
        Field street=ui.field(form,"Địa chỉ",address==null?"":address.street,InputType.TYPE_CLASS_TEXT,180,false);
        Button save=ui.button(form,"Lưu địa chỉ",() -> {
            Address updated=new Address(name.value(),street.value(),address==null?28:address.tenths);
            if(address==null) data.addresses.add(updated); else data.addresses.set(app.editingAddress,updated);
            app.editingAddress=-2;
            data.save();
            app.navigate(ADDRESSES);
        });
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty()&&!street.value().isEmpty());
        ui.watch(name.entry,v -> validate.run()); ui.watch(street.entry,v -> validate.run()); validate.run();
        ui.button(form,"Hủy",() -> { app.editingAddress=-2; app.navigate(ADDRESSES); },true);
    }

    private void focusAddressForm() {
        android.widget.ScrollView scroll=get(app.screen,R.id.page_scroll);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    void wallet() {
        ui.hero(app.slot(R.id.hero),"Số dư mẫu","500.000đ","Ưu tiên phương thức đã chọn khi đặt đơn.",R.drawable.ic_card);
        LinearLayout items=ui.card(app.slot(R.id.items));
        ui.title(items,"Phương thức thanh toán");
        for(int i=0;i<PAYMENT.length;i++) {
            int selection=i;
            ui.link(items,PAYMENT[i],data.payment==i?"Đang sử dụng":"Chọn phương thức này",R.drawable.ic_card,
                () -> { data.payment=selection; app.changed(); });
        }
    }

    void login() {
        ui.hero(app.slot(R.id.hero),"Đi chợ online","Chào bạn","Đăng nhập hoặc đăng ký bằng số điện thoại.",R.drawable.market_basket);
        LinearLayout card=ui.card(app.slot(R.id.items));
        Field phone=ui.field(card,"Số điện thoại",app.otpPhone.isEmpty()?data.phone:app.otpPhone,InputType.TYPE_CLASS_PHONE,10,false);
        ui.note(card,"Bản mẫu dùng OTP hiển thị trong app.");
        if(AdminStore.SAMPLE_PHONE.equals(app.otpPhone)) ui.badge(card,"Quản trị viên mẫu");
        Button next=ui.button(card,"Tiếp tục",() -> { app.otpPhone=digits(phone.value()); app.navigate(OTP); });
        Runnable validate=() -> { String digits=digits(phone.value()); next.setEnabled(digits.length()==10&&digits.startsWith("0")); };
        ui.watch(phone.entry,v -> validate.run()); validate.run();
    }

    void otp() {
        String code=MainActivity.SAMPLE_OTP;
        ui.hero(app.slot(R.id.hero),"Số điện thoại",app.otpPhone,"Nhập mã để hoàn tất đăng nhập mẫu.",R.drawable.ic_user);
        LinearLayout card=ui.card(app.slot(R.id.items));
        ui.title(card,"Mã thử: "+code);
        Field field=ui.field(card,"Mã OTP","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD,6,false);
        Button confirm=ui.button(card,"Xác nhận",() -> app.finishLogin(field.value()));
        confirm.setEnabled(false);
        ui.watch(field.entry,value -> {
            confirm.setEnabled(value.equals(code));
            field.helper(value.length()==code.length()&&!value.equals(code)?"Mã chưa đúng.":"",true,ui.color(R.color.muted));
        });
    }

    void complaint() {
        Order order=app.order();
        ui.hero(app.slot(R.id.hero),"Đơn "+order.code(),order.complaint.isEmpty()?"Báo vấn đề về đơn":"Đã gửi khiếu nại",
            order.complaint.isEmpty()?"Gửi trong 2 giờ kể từ khi nhận hàng.":order.complaintStatus.label,R.drawable.ic_chat);
        LinearLayout card=ui.card(app.slot(R.id.items));
        if(!order.complaint.isEmpty()) {
            ui.body(card,order.complaint);
            if(order.complaintPhoto) ui.badge(card,"Có ảnh mẫu");
            if(order.refundAmount>0) ui.price(card,"Khoản hoàn đã duyệt",order.refundAmount,true);
            return;
        }
        String[] reasons={"Thiếu món","Sai món","Dập nát"};
        Field note=ui.field(card,"Mô tả","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE,160,true);
        boolean[] photo={false};
        IntSupplier reason=ui.choiceButton(card,"Vấn đề",reasons);
        ui.photoButton(card,"ảnh mẫu",false,attached -> photo[0]=attached);
        Button send=ui.button(card,"Gửi khiếu nại mẫu",() -> {
            order.complaint=reasons[reason.getAsInt()]+" · "+note.value(); order.complaintPhoto=photo[0]; app.changed();
        });
        send.setEnabled(false);
        ui.watch(note.entry,v -> send.setEnabled(!note.value().isEmpty()));
    }

    void review() {
        Order order=app.order();
        ui.hero(app.slot(R.id.hero),"Đơn "+order.code(),"Chấm điểm đơn hàng","Chọn sao riêng cho tài xế và từng sạp.",R.drawable.ic_star);
        LinearLayout list=app.slot(R.id.items);
        LinearLayout driver=ui.card(list);
        ui.title(driver,"Tài xế");
        int[] driverScore={order.driverRating};
        int[] shopScores=new int[order.stops.size()];
        rating(driver,driverScore[0],value -> driverScore[0]=value);
        for(int i=0;i<order.stops.size();i++) {
            int index=i;
            Stop stop=order.stops.get(i);
            LinearLayout card=ui.card(list);
            ui.title(card,stop.shop);
            shopScores[index]=stop.rating;
            rating(card,stop.rating,value -> shopScores[index]=value);
        }
        ui.button(list,"Lưu đánh giá",() -> {
            order.driverRating=driverScore[0];
            boolean rated=driverScore[0]>0;
            for(int i=0;i<order.stops.size();i++) {
                order.stops.get(i).rating=shopScores[i];
                rated|=shopScores[i]>0;
            }
            if(rated) { data.save(); app.navigate(TRACKING); }
        });
    }

    private void rating(LinearLayout card,int current,java.util.function.IntConsumer choose) {
        LinearLayout row=ui.row(card,5);
        int[] score={current};
        Runnable[] render=new Runnable[1];
        render[0]=() -> {
            row.removeAllViews();
            for(int i=1;i<=5;i++) {
                int stars=i;
                android.widget.ImageButton button=ui.icon(row,R.drawable.ic_star,i+" sao",() -> {
                    score[0]=stars; choose.accept(stars); render[0].run();
                });
                if(i<=score[0]) { button.setBackgroundResource(R.drawable.bg_forest_pill); ui.tint(button,Color.WHITE); }
                row.addView(button,new LinearLayout.LayoutParams(ui.dp(44),ui.dp(44)));
            }
        };
        render[0].run();
    }
}
