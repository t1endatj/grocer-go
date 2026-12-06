package com.example.grocergo.ui.cart;

import android.view.Gravity;
import android.widget.LinearLayout;
import com.example.grocergo.DemoStore;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MarketViews;
import com.example.grocergo.R;
import java.util.List;
import static com.example.grocergo.MainActivity.Page.CHECKOUT;
import static com.example.grocergo.MarketData.*;

public final class CartScreen {
    private final MarketViews ui;
    private final DemoStore data;
    private final MainActivity app;
    private final String[] slots=deliverySlots();
    private final String[] stockChoices=stockOptions();

    public CartScreen(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        this.app=app;
    }

    public void showCart() {
        LinearLayout items=app.slot(R.id.items);
        if(data.cartLines().isEmpty()) {
            items.setGravity(Gravity.CENTER);
            ui.emptyState(items,R.drawable.market_basket,"Giỏ hàng đang trống",
                "Chọn món bạn cần rồi thêm vào giỏ.","Đi chợ",app::shop);
            return;
        }
        for(Line line:data.cartLines()) bindCartLine(items,line);

        Quote quote=data.cartQuote();
        LinearLayout summary=ui.card(app.slot(R.id.totals));
        ui.price(summary,"Tiền hàng tạm tính",quote.goods,true);
        ui.button(summary,"Tiếp tục đặt đơn",() -> app.navigate(CHECKOUT));
    }

    private void bindCartLine(LinearLayout items,Line line) {
        LinearLayout card=ui.card(items);
        ui.food(card,line,false);
        boolean deliverable=data.estimatedPrice(line.productId)>0;
        if(!deliverable) ui.note(card,"Chưa giao được món này tại địa chỉ đã chọn.");
        ui.watch(ui.lineNoteField(card,line.note()),value -> data.setCartNote(line,value));
        ui.quantity(card,weight(line.grams()),line.quantity()>1,deliverable && data.cartRoom(line.productId)>0,
            () -> updateCartQuantity(line,line.quantity()-1),() -> updateCartQuantity(line,line.quantity()+1));
        LinearLayout row=ui.row(card,0);
        ui.smallAction(row,"Xóa món",() -> {
            if(data.removeCartLine(line)) app.refresh();
        });
    }

    private void updateCartQuantity(Line line,int quantity) {
        if(data.setCartQuantity(line,quantity)) app.refresh();
    }

    public void showCheckout() {
        LinearLayout footer=app.actionFooter();
        bindDelivery(app.slot(R.id.delivery));
        bindStockPolicy(app.slot(R.id.policy));

        LinearLayout items=ui.card(app.slot(R.id.items));
        ui.title(items,"Món đã chọn");
        for(Line line:data.cartLines()) ui.food(items,line);

        Quote quote=data.cartQuote();
        bindPayment(app.slot(R.id.totals),quote);
        ui.price(footer,"Tổng ước tính",quote.total(),true);
        ui.price(footer,"Khoản tạm giữ mẫu",quote.hold(),false);
        ui.note(footer,"Đơn mẫu không thu tiền.");
        boolean canPlace=data.canPlaceOrder();
        if(!canPlace && !data.cartLines().isEmpty()) {
            ui.note(footer,"Có món chưa giao được. Đổi địa chỉ hoặc quay lại giỏ để bỏ món.");
        }
        ui.button(footer,"Đặt đơn mẫu",app::placeOrder).setEnabled(canPlace);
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
        ui.link(delivery,"Khung giờ giao","Ngày mai · "+slots[data.selectedSlot()],R.drawable.ic_clock,() ->
            ui.pick("Ngày mai",slots,data.selectedSlot(),index -> {
                data.selectSlot(index);
                app.refresh();
            }));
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
        ui.link(totals,data.selectedPaymentLabel(),"Đổi phương thức thanh toán mẫu",R.drawable.ic_card,app::wallet);
        ui.price(totals,"Tiền món",quote.goods,false);
        ui.price(totals,"Phí giao · "+quote.route(),quote.delivery,false);
        ui.divider(totals);
        ui.note(totals,"Tạm giữ gồm tổng ước tính và "+money(quote.hold()-quote.total())+
            " dự phòng. Phần dư được giải phóng sau khi đối chiếu số cân.");
    }
}
