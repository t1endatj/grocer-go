package com.example.grocergo.ui.customer;

import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.res.ColorStateList;
import android.app.AlertDialog;
import com.example.grocergo.data.DeliveryWindows;
import com.example.grocergo.ui.customer.PurchaseAmount;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.MainActivity;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.util.List;
import static com.example.grocergo.util.Formatters.money;

import static com.example.grocergo.MainActivity.Page.CHECKOUT;
import static com.example.grocergo.model.MarketData.*;

// hiển thị giỏ hàng và bước xác nhận trước khi đặt đơn
public final class CartScreen {
    private final MarketViews ui;
    private final DemoStore data;
    private final MainActivity app;
    private final MealSuggestions meals;
    private final String[] stockChoices=stockOptions();

    public CartScreen(MarketViews ui,DemoStore data,MainActivity app,MealSuggestions meals) {
        this.ui=ui;
        this.data=data;
        this.app=app;
        this.meals=meals;
    }

    // tính tiền các món đã chọn và chặn đi tiếp nếu có món chưa hợp lệ
    public void showCart() {
        data.refreshCartPrices();
        LinearLayout items=app.slot(R.id.items);
        boolean hasMealIngredients=meals.bindCart(items);
        if(data.cartLines().isEmpty()) {
            if(hasMealIngredients) return;
            items.setGravity(Gravity.CENTER);
            ui.emptyState(items,R.drawable.market_basket,"Giỏ hàng đang trống",
                "Chọn món bạn cần rồi thêm vào giỏ.","Đi chợ",app::shop);
            return;
        }
        CheckBox all=checkbox(ui.card(items),"Chọn tất cả món giao được",false);

        LinearLayout summary=ui.card(app.slot(R.id.totals));
        TextView count=ui.note(summary,"");
        TextView amount=ui.price(summary,"Tiền hàng tạm tính",0,true);
        Button next=ui.button(summary,"Tiếp tục đặt đơn",() -> app.navigate(CHECKOUT));
        Set<Line> invalid=new HashSet<>();
        Map<Line,CheckBox> checkboxes=new LinkedHashMap<>();
        Runnable update=() -> {
            boolean hasDeliverable=false, allSelected=true;
            for(Map.Entry<Line,CheckBox> entry:checkboxes.entrySet()) {
                Line line=entry.getKey();
                boolean deliverable=data.estimatedPrice(line.productId)>0;
                hasDeliverable|=deliverable;
                if(deliverable && !line.isSelected()) allSelected=false;
                entry.getValue().setChecked(line.isSelected());
                entry.getValue().setEnabled(deliverable || line.isSelected());
            }
            all.setEnabled(hasDeliverable);
            all.setChecked(hasDeliverable && allSelected);
            List<Line> lines=data.selectedCartLines();
            count.setText(lines.size()+" món đã chọn");
            amount.setText(money(lines.stream().mapToInt(Line::price).sum()));
            next.setEnabled(data.canCheckout() && invalid.stream().noneMatch(Line::isSelected));
        };
        for(Line line:data.cartLines()) bindCartLine(items,line,checkboxes,invalid,update);
        all.setOnClickListener(v -> {
            data.selectAllCartLines(all.isChecked());
            update.run();
        });
        update.run();
    }

    // lưu ghi chú và cập nhật khối lượng, giá của từng dòng trong giỏ
    private void bindCartLine(LinearLayout items,Line line,Map<Line,CheckBox> checkboxes,
                              Set<Line> invalid,Runnable update) {
        LinearLayout card=ui.card(items);
        boolean deliverable=data.estimatedPrice(line.productId)>0;
        CheckBox select=checkbox(card,"Chọn "+line.product().name,line.isSelected());
        checkboxes.put(line,select);
        select.setOnClickListener(v -> {
            data.selectCartLine(line,select.isChecked());
            update.run();
        });

        ui.food(card,line,false);
        if(!deliverable) ui.note(card,"Chưa giao được món này tại địa chỉ đã chọn.");
        int initial=line.quantity();
        PurchaseAmount.bind(ui,card,line.product(),initial,
            () -> deliverable?line.quantity()+data.cartRoom(line.productId):initial,amount -> {
            if(amount==0) invalid.add(line);
            else {
                invalid.remove(line);
                if(data.setCartQuantity(line,amount)) {
                    if(!line.product().byWeight()) { app.refresh(); return; }
                    MarketViews.text(card,R.id.amount,money(line.price()));
                    MarketViews.text(card,R.id.note,line.describe(0));
                }
            }
            update.run();
        });
        ui.watch(ui.lineNoteField(card,line.note()),value -> data.setCartNote(line,value));
        LinearLayout row=ui.row(card,0);
        ui.smallAction(row,"Xóa món",() -> {
            if(data.removeCartLine(line)) app.refresh();
        });
    }

    private CheckBox checkbox(LinearLayout target,String label,boolean checked) {
        CheckBox box=new CheckBox(target.getContext());
        box.setText(label);
        box.setMinHeight(ui.dp(44));
        box.setButtonTintList(ColorStateList.valueOf(ui.color(R.color.forest)));
        box.setChecked(checked);
        ui.append(target,box,0);
        return box;
    }

    public void showCheckout() {
        data.refreshCartPrices();
        Order preview=data.checkoutPreview();
        LinearLayout footer=app.actionFooter();
        bindDelivery(app.slot(R.id.delivery));
        bindStockPolicy(app.slot(R.id.policy));

        LinearLayout items=ui.card(app.slot(R.id.items));
        ui.title(items,"Món đã chọn");
        for(int i=0;i<preview.lineCount();i++) {
            Line line=preview.line(i);
            ui.food(items,line);
            if(line.product().isAwaitingShop())
                ui.note(items,"Chưa ghép được sạp trong giới hạn 3 điểm lấy. Món này không bị tạm giữ tiền.");
        }

        Quote quote=preview.currentQuote();
        bindPayment(app.slot(R.id.totals),quote);
        ui.price(footer,"Tổng ước tính",quote.total(),true);
        ui.price(footer,"Khoản tạm giữ mẫu",quote.hold(),false);
        boolean hasItems=data.canCheckout();
        boolean validDelivery=data.hasValidDelivery(DeliveryWindows.now());
        boolean enoughBalance=data.walletBalance()>=quote.hold();
        if(!hasItems) ui.note(footer,"Quay lại giỏ và kiểm tra các món đã chọn.");
        else if(!validDelivery) ui.note(footer,"Chọn ngày và khung giờ giao còn mở.");
        else if(!enoughBalance) ui.note(footer,"Số dư ví chưa đủ khoản tạm giữ.");
        ui.button(footer,"Đặt đơn mẫu",app::placeOrder).setEnabled(hasItems && validDelivery && enoughBalance);
    }

    private void bindDelivery(LinearLayout target) {
        LinearLayout delivery=ui.card(target);
        ui.title(delivery,"Nhận hàng");
        List<Address> addresses=data.deliveryAddresses();
        String[] labels=new String[addresses.size()];
        for(int i=0;i<labels.length;i++) {
            Address address=addresses.get(i);
            labels[i]=address.name+" · "+address.street;
        }
        ui.link(delivery,"Địa chỉ giao",labels[data.selectedAddress()],R.drawable.ic_pin,() ->
            ui.pick("Địa chỉ giao",labels,data.selectedAddress(),index -> {
                data.selectAddress(index);
                app.refresh();
            }));
        ui.button(delivery,"Quản lý địa chỉ",app::addresses,true);
        long now=DeliveryWindows.now();
        long current=data.deliveryDay(now);
        ui.link(delivery,"Ngày giao",DeliveryWindows.label(current),R.drawable.ic_clock,() -> {
            String[] dates=new String[3];
            int selected=0;
            for(int i=0;i<dates.length;i++) {
                long day=DeliveryWindows.day(now,i);
                dates[i]=DeliveryWindows.label(day);
                if(day==current) selected=i;
            }
            ui.pick("Ngày giao",dates,selected,index -> {
                data.chooseDelivery(DeliveryWindows.day(now,index),"");
                app.refresh();
            });
        });
        String window=data.deliveryWindow();
        ui.link(delivery,"Khung giờ giao",data.hasValidDelivery(now)?window:"Chọn khung giờ",
            R.drawable.ic_clock,() -> pickWindow(current));
    }

    // hiển thị cả các ca đã qua giờ chốt để khách biết vì sao không chọn được
    private void pickWindow(long day) {
        List<DeliveryWindows.Slot> slots=data.deliverySlots();
        if(slots.isEmpty()) {
            new AlertDialog.Builder(app).setTitle("Chưa có khung giờ")
                .setMessage("Khung giờ giao chưa được cấu hình cho các món đã chọn.")
                .setPositiveButton("Đóng",null).show();
            return;
        }
        LinearLayout list=new LinearLayout(app);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(ui.dp(16),0,ui.dp(16),0);
        ScrollView scroll=new ScrollView(app);
        scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(app).setTitle("Khung giờ · "+DeliveryWindows.label(day))
            .setView(scroll).setNegativeButton("Đóng",null).create();
        for(DeliveryWindows.Slot slot:slots) {
            boolean available=slot.available(day,DeliveryWindows.now());
            Button button=ui.button(list,slot.label+(available?"":" · Đã đóng"),() -> {
                if(!slot.available(day,DeliveryWindows.now())) return;
                data.chooseDelivery(day,slot.label);
                dialog.dismiss();
                app.refresh();
            },true);
            button.setEnabled(available);
            if(!available) button.setAlpha(.5f);
        }
        dialog.show();
    }

    private void bindStockPolicy(LinearLayout target) {
        LinearLayout policy=ui.card(target);
        ui.title(policy,"Nếu sạp hết hàng");
        ui.choices(policy,stockChoices,data.selectedStockOption(),index -> {
            data.selectStockOption(index);
            app.refresh();
        });
        ui.note(policy,data.selectedStockOption()==0?
            "Tự động chuyển món và ghi chú sang sạp khác. Nếu hết sạp thay thế, món sẽ được bỏ.":
            "Chỉ giao các món còn hàng. Nếu hết tất cả món, đơn sẽ hủy.");
    }

    private void bindPayment(LinearLayout target,Quote quote) {
        LinearLayout totals=ui.card(target);
        ui.title(totals,"Thanh toán");
        ui.link(totals,"Ví đi chợ","Số dư "+money(data.walletBalance())+" · Nạp tiền",R.drawable.ic_card,app::wallet);
        ui.price(totals,"Tiền món",quote.goods,false);
        ui.price(totals,"Phí giao",quote.delivery,false);
        ui.note(totals,quote.route());
        ui.note(totals,quote.feesDescription());
        ui.divider(totals);
        ui.note(totals,"Tạm giữ gồm tổng ước tính và "+money(quote.hold()-quote.total())+
            " dự phòng. Phần dư được giải phóng sau khi đối chiếu số cân.");
    }
}
