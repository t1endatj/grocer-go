package com.example.grocergo.ui.admin;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.example.grocergo.R;

import com.example.grocergo.MainActivity;
import com.example.grocergo.data.AdminStore;
import com.example.grocergo.data.DemoOrders;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.OrderPhotos;
import com.example.grocergo.ui.map.OsmMapPicker;
import com.example.grocergo.data.DemoStore;

import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.number;

import static com.example.grocergo.data.AdminStore.*;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.service.ShippingCalculator.feeAtDistance;
import static com.example.grocergo.ui.common.MarketViews.Field;

// hiển thị các màn vận hành mẫu dành cho quản trị viên
public final class AdminScreens {
    private static final int TK_NUM=InputType.TYPE_CLASS_NUMBER;
    private static final int TK_TEXT=InputType.TYPE_CLASS_TEXT;
    private static final int TK_DECIMAL=TK_NUM|InputType.TYPE_NUMBER_FLAG_DECIMAL;
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoOrders orders;
    private final AdminStore state;
    private int partnerFilter;
    private int editingArea=-2;

    public AdminScreens(MainActivity app,MarketViews ui,DemoStore data) {
        this.app=app; this.ui=ui; orders=data.orders(); state=data.admin();
    }

    public void orders() {
        int active=0, delivered=0, awaiting=0;
        for(Order order:orders.history()) {
            if(order.delivered) delivered++;
            else if(order.stage()!=Stage.CANCELLED) active++;
            if(!order.complaint.isEmpty() && order.complaintStatus==ComplaintStatus.PENDING) awaiting++;
        }
        ui.hero(app.slot(R.id.hero),"Quản trị viên · Bản mẫu","Điều hành đơn hàng",
            active+" đang xử lý · "+delivered+" đã giao · "+awaiting+" chờ duyệt khiếu nại",R.drawable.market_basket);
        LinearLayout tools=app.slot(R.id.tools);
        ui.heading(tools,"Công cụ quản trị","",null);
        ui.link(tools,"Duyệt đối tác","Hồ sơ gian hàng và tài xế",R.drawable.ic_user,() -> app.navigate(ADMIN_PARTNERS));
        ui.link(tools,"Khu vực và khung giờ","Bán kính phục vụ và giờ chốt đơn",R.drawable.ic_pin,() -> app.navigate(ADMIN_AREAS));
        ui.link(tools,"Phí giao và phân đơn","Bảng phí, điểm lấy và tỷ lệ xoay vòng",R.drawable.ic_cart,() -> app.navigate(ADMIN_RULES));
        ui.link(tools,"Cảnh báo","Giá bất thường và dấu hiệu gian lận",R.drawable.ic_order,() -> app.navigate(ADMIN_ALERTS));
        ui.link(tools,"Khiếu nại và hoàn tiền","Xử lý yêu cầu trên đơn đã giao",R.drawable.ic_chat,() -> app.navigate(ADMIN_COMPLAINTS));
        ui.link(tools,"Đối soát và chi trả","Tiền hàng, hoa hồng và khấu trừ hoàn",R.drawable.ic_card,() -> app.navigate(ADMIN_PAYOUTS));
        LinearLayout items=app.slot(R.id.items);
        ui.heading(items,"Đơn đã đặt trên Android","",null);
        for(Order order:orders.history()) {
            String detail=order.stage().label+" · "+order.window()+" · "+money(order.total());
            if(order.isOverdue(System.currentTimeMillis())) detail="Quá giờ giao · "+detail;
            ui.link(items,order.code(),detail,R.drawable.ic_order,() -> inspectOrder(order));
        }
        ui.button(items,"Đăng xuất quản trị",app::logout,true);
    }

    private void inspectOrder(Order order) {
        StringBuilder route=new StringBuilder();
        for(Stop stop:order.stops) {
            if(route.length()>0) route.append("\n");
            route.append(stop.shop).append(" · ").append(stop.state.label);
        }
        String driver=order.dispatchDriver.isEmpty()?"Chưa gán":order.dispatchDriver;
        String details=order.stage().label+"\n"+order.address.street+"\n"+order.window()
            +"\nTài xế: "+driver+"\n"+order.currentQuote().route()+"\n\n"
            +(route.length()>0?route.toString():"Không còn điểm lấy.");
        AlertDialog.Builder overview=new AlertDialog.Builder(app).setTitle("Đơn "+order.code())
            .setMessage(details).setNegativeButton("Đóng",null);
        List<Partner> drivers=state.approvedDrivers();
        if(order.isOverdue(System.currentTimeMillis())) {
            overview.setPositiveButton("Hủy đơn quá giờ",(dialog,button) -> confirmOverdueCancellation(order));
        } else if(!drivers.isEmpty() && !order.claimed && order.stage()!=Stage.CANCELLED && !order.isDelivered()) {
            String[] labels=drivers.stream().map(partner -> partner.name+" · "+partner.detail).toArray(String[]::new);
            overview.setPositiveButton("Gán tài xế",(dialog,button) -> ui.pick("Tài xế đã duyệt",labels,
                drivers.indexOf(state.partner(order.dispatchDriverId)),index -> {
                    Partner selected=drivers.get(index);
                    if(com.example.grocergo.data.RemoteActions.enabled()) {
                        com.example.grocergo.data.RemoteActions.send("assignDriver",order.number(),selected.id);return;
                    }
                    order.dispatchDriver=selected.name;
                    order.dispatchDriverId=selected.id;
                    app.changed();
                }));
        }
        overview.show();
    }

    private void confirmOverdueCancellation(Order order) {
        new AlertDialog.Builder(app).setTitle("Hủy đơn "+order.code()+"?")
            .setMessage("Đơn đã quá khung giờ giao. Ví khách sẽ nhận lại "+money(order.hold())+" tạm giữ.")
            .setNegativeButton("Giữ đơn",null).setPositiveButton("Hủy và hoàn tiền",(dialog,button) -> {
                orders.cancelOverdue(order,System.currentTimeMillis());
                app.refresh();
            }).show();
    }

    // xem và duyệt hồ sơ đăng ký của người bán hoặc tài xế
    public void partners() {
        ui.hero(app.slot(R.id.hero),"Hồ sơ mẫu","Duyệt đối tác","Xác nhận gian hàng và tài xế trước khi vận hành.",R.drawable.ic_user);
        ui.choices(app.slot(R.id.tools),new String[]{"Tất cả","Gian hàng","Tài xế"},partnerFilter,index -> {
            partnerFilter=index;
            app.refresh();
        });
        LinearLayout items=app.slot(R.id.items);
        for(Partner partner:state.partners) {
            if(partnerFilter!=0 && (partnerFilter==2)!=partner.driver) continue;
            ui.link(items,partner.name,partner.status.label+" · "+partner.detail,
                partner.driver?R.drawable.ic_truck:R.drawable.ic_shop,() -> inspectPartner(partner));
        }
    }

    private void inspectPartner(Partner partner) {
        AlertDialog.Builder detail=new AlertDialog.Builder(app).setTitle(partner.name)
            .setMessage(partner.detail+"\n"+partner.status.label)
            .setNegativeButton("Đóng",null);
        if(partner.status==PartnerStatus.PENDING) {
            detail.setPositiveButton("Duyệt",(dialog,button) -> decidePartner(partner,PartnerStatus.APPROVED));
            detail.setNeutralButton("Từ chối",(dialog,button) -> decidePartner(partner,PartnerStatus.REJECTED));
        }
        detail.show();
    }

    private void decidePartner(Partner partner,PartnerStatus status) {
        partner.status=status;
        state.save();
        app.refresh();
    }

    public void areas() {
        ui.hero(app.slot(R.id.hero),"Khu vực mẫu","Khu vực và khung giờ","Lưu bán kính, giờ chốt và khung giao cho mỗi khu vực.",R.drawable.ic_pin);
        LinearLayout tools=app.slot(R.id.tools);
        if(editingArea==-2) ui.button(tools,"Thêm khu vực",() -> { editingArea=-1; app.render(0); });
        else areaForm(tools);
        LinearLayout items=app.slot(R.id.items);
        for(int i=0;i<state.areas.size();i++) {
            final int index=i;
            Area area=state.areas.get(i);
            String status=area.center==null?"Cần ghim tâm khu vực":area.active?"Đang mở":"Đã đóng";
            ui.link(items,area.name,status+" · Tươi "+area.freshRadius+" km · Khô "+area.dryRadius+" km · "+area.start+" – "+area.end,
                R.drawable.ic_pin,() -> { editingArea=index; app.render(0); });
        }
    }

    private void areaForm(LinearLayout tools) {
        Area area=editingArea>=0?state.areas.get(editingArea):new Area("",4,8,"07:30","08:30","09:30",true,null);
        LinearLayout card=ui.card(tools);
        ui.title(card,editingArea>=0?"Chỉnh khu vực":"Khu vực mới");
        Field name=ui.field(card,"Tên khu vực",area.name,TK_TEXT,55,false);
        GeoPoint[] center={area.center};
        Button map=ui.button(card,center[0]==null?"Ghim tâm khu vực":"Tâm khu vực · "+center[0].label(),() -> {},true);
        Field fresh=ui.field(card,"Bán kính đồ tươi (km)",""+area.freshRadius,TK_NUM,3,false);
        Field dry=ui.field(card,"Bán kính đồ khô (km)",""+area.dryRadius,TK_NUM,3,false);
        Field cutoff=ui.field(card,"Giờ chốt (HH:mm)",area.cutoff,TK_TEXT,5,false);
        Field start=ui.field(card,"Giao từ (HH:mm)",area.start,TK_TEXT,5,false);
        Field end=ui.field(card,"Giao đến (HH:mm)",area.end,TK_TEXT,5,false);
        ui.note(card,"Giờ chốt phải sớm hơn giờ bắt đầu giao.");
        boolean[] active={area.active};
        ui.toggleButton(card,area.active,"Đang mở · Bấm để đóng","Đã đóng · Bấm để mở",value -> active[0]=value);
        Button save=ui.button(card,"Lưu khu vực",() -> {
            Area entry=new Area(name.value(),number(fresh.value()),number(dry.value()),cutoff.value(),start.value(),end.value(),
                active[0],center[0]);
            if(editingArea<0) state.areas.add(entry); else state.areas.set(editingArea,entry);
            editingArea=-2;
            state.save();
            app.render(0);
        });
        Runnable validate=() -> save.setEnabled(!name.value().isEmpty() && center[0]!=null
            && number(fresh.value())>0 && number(fresh.value())<=100 && number(dry.value())>0 && number(dry.value())<=100
            && time(cutoff.value()) && time(start.value()) && time(end.value())
            && cutoff.value().compareTo(start.value())<0 && start.value().compareTo(end.value())<0);
        map.setOnClickListener(v -> OsmMapPicker.show(ui,card,center[0],point -> {
            center[0]=point;
            map.setText("Tâm khu vực · "+point.label());
            validate.run();
        }));
        watch(validate,name,fresh,dry,cutoff,start,end);
        ui.button(card,"Hủy",() -> { editingArea=-2; app.render(0); },true);
    }

    // chỉnh tham số phí giao và xem ví dụ tiền phí trước khi lưu
    public void rules() {
        ui.hero(app.slot(R.id.hero),"Bản mẫu","Phí giao và phân đơn","Giá giao mới áp dụng cho giỏ hàng và đơn đặt sau khi lưu.",R.drawable.ic_cart);
        LinearLayout card=ui.card(app.slot(R.id.items));
        FeePolicy fees=state.fees;
        Field base=integer(card,"Phí cơ bản (đ)",fees.base,6);
        Field included=decimal(card,"Km có trong phí cơ bản",fees.includedTenths);
        Field perKm=integer(card,"Phí mỗi km vượt (đ)",fees.perKm,6);
        Field perStop=integer(card,"Phí mỗi điểm lấy thêm (đ)",fees.perStop,6);
        Field commission=integer(card,"Hoa hồng gian hàng (%)",fees.commissionPercent,3);
        Field gap=decimal(card,"Khoảng cách tối đa giữa điểm lấy (km)",state.maxGapTenths);
        Field rotation=integer(card,"Tỷ lệ xoay vòng cho sạp mới (%)",state.rotationPercent,3);
        ui.note(card,"Khoảng cách và tỷ lệ xoay vòng là cấu hình mẫu cho bộ phân đơn.");
        Button save=ui.button(card,"Lưu quy tắc mẫu",() -> {
            state.fees=feesFrom(base,included,perKm,perStop,commission);
            state.maxGapTenths=tenths(gap.value());
            state.rotationPercent=number(rotation.value());
            state.save();
            app.refresh();
        });
        Runnable validate=() -> {
            FeePolicy candidate=feesFrom(base,included,perKm,perStop,commission);
            boolean valid=candidate!=null && tenths(gap.value())>=1 && tenths(gap.value())<=200
                && !rotation.value().isEmpty() && number(rotation.value())<=100;
            save.setEnabled(valid);
            perStop.helper(valid?"Ví dụ 2,9 km, hai điểm lấy: "+money(feeAtDistance(29,2,candidate)):"",false,ui.color(R.color.muted));
        };
        watch(validate,base,included,perKm,perStop,commission,gap,rotation);
    }

    private FeePolicy feesFrom(Field base,Field included,Field perKm,Field perStop,Field commission) {
        int km=tenths(included.value());
        int percent=number(commission.value());
        if(km<0 || km>300 || base.value().isEmpty() || perKm.value().isEmpty() || perStop.value().isEmpty()
                || commission.value().isEmpty() || percent>100) return null;
        return new FeePolicy(number(base.value()),km,number(perKm.value()),number(perStop.value()),percent);
    }

    public void alerts() {
        int threshold=state.highVariance?state.highThreshold:state.normalThreshold;
        ui.hero(app.slot(R.id.hero),"Theo dõi vận hành","Cảnh báo giá và gian lận",
            "Ngưỡng đang áp dụng: "+threshold+"%.",R.drawable.ic_order);
        LinearLayout settings=ui.card(app.slot(R.id.tools));
        Field normal=integer(settings,"Ngưỡng thường (%)",state.normalThreshold,2);
        Field high=integer(settings,"Ngưỡng mùa biến động (%)",state.highThreshold,2);
        boolean[] highVariance={state.highVariance};
        ui.toggleButton(settings,state.highVariance,"Biến động giá cao: Bật","Biến động giá cao: Tắt",value -> highVariance[0]=value);
        Button save=ui.button(settings,"Lưu ngưỡng mẫu",() -> {
            state.normalThreshold=number(normal.value());
            state.highThreshold=number(high.value());
            state.highVariance=highVariance[0];
            state.save();
            app.refresh();
        });
        watch(() -> save.setEnabled(number(normal.value())>0 && number(high.value())>=number(normal.value())),normal,high);
        LinearLayout items=app.slot(R.id.items);
        for(Alert alert:state.alerts) {
            LinearLayout card=ui.card(items);
            ui.title(card,alert.title);
            ui.note(card,alert.shop+" · "+alert.detail);
            ui.badge(card,alert.reviewed?"Đã xem":alert.variance>=0 && alert.variance<threshold?"Dưới ngưỡng":"Cần xem");
            if(!alert.reviewed) ui.button(card,"Đánh dấu đã xem",() -> {
                alert.reviewed=true; state.save(); app.refresh();
            },true);
        }
    }

    // đối chiếu bằng chứng của khách, sạp và tài xế trước khi duyệt hoàn
    public void complaints() {
        ui.hero(app.slot(R.id.hero),"Đơn trên điện thoại","Khiếu nại và hoàn tiền",
            "Đối chiếu ảnh và hoàn toàn bộ giá trị món bị lỗi.",R.drawable.ic_chat);
        LinearLayout items=app.slot(R.id.items);
        for(Order order:orders.history()) if(!order.complaint.isEmpty()) {
            LinearLayout card=ui.card(items);
            ui.title(card,order.code());
            ui.note(card,order.complaint);
            ui.badge(card,order.complaintStatus.label);
            complaintEvidence(card,order);
            if(order.refundAmount>0) ui.price(card,"Đã hoàn vào ví khách",order.refundAmount,true);
            if(order.complaintStatus==ComplaintStatus.PENDING) {
                if(order.complaintLine>=0 && order.complaintLine<order.lineCount()) {
                    ui.price(card,"Hoàn 100% tiền món",order.actual(order.complaintLine),true);
                    ui.button(card,"Duyệt hoàn tiền",() -> confirmRefund(order,order.complaintLine));
                } else ui.button(card,"Chọn món cần hoàn",() -> chooseRefundLine(order));
                ui.button(card,"Từ chối yêu cầu",() -> {
                    orders.resolveComplaint(order,-1,false);
                    app.refresh();
                },true);
            }
        }
        if(items.getChildCount()==0) ui.note(ui.card(items),"Gửi khiếu nại từ một đơn đã giao để thử màn này.");
    }

    private void complaintEvidence(LinearLayout card,Order order) {
        if(order.complaintLine>=0 && order.complaintLine<order.lineCount()) {
            ui.body(card,order.line(order.complaintLine).product().name+" · "+order.assignedShop(order.complaintLine));
        }
        evidencePhotos(card,"Ảnh của khách",order.complaintPhotos(),
            order.hasComplaintPhoto()?"Có ảnh mẫu.":"Chưa có ảnh của khách.");
        for(int i=0;i<order.lineCount();i++) {
            if(order.isCancelledLine(i) || (order.complaintLine>=0 && order.complaintLine!=i)) continue;
            String title="Ảnh cân · "+order.line(i).product().name;
            String note=order.line(i).fixedWeight()?"Món bán theo số lượng.":
                order.hasScalePhoto(i)?"Có ảnh cân mẫu.":"Chưa có ảnh cân.";
            evidencePhotos(card,title,order.scalePhotos(i),note);
        }
        evidencePhotos(card,"Ảnh bàn giao",order.handoverPhotos(),"Chưa có ảnh bàn giao.");
    }

    private void evidencePhotos(LinearLayout card,String title,List<String> sources,String emptyMessage) {
        ui.title(card,title);
        if(sources==null || sources.isEmpty()) ui.note(card,emptyMessage);
        else OrderPhotos.showList(ui,card,sources,title);
    }

    private void chooseRefundLine(Order order) {
        List<Integer> indexes=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        for(int i=0;i<order.lineCount();i++) if(!order.isCancelledLine(i)) {
            indexes.add(i);
            labels.add(order.line(i).product().name+" · "+money(order.actual(i)));
        }
        if(!labels.isEmpty()) ui.pick("Chọn món cần hoàn",labels.toArray(new String[0]),-1,
            index -> confirmRefund(order,indexes.get(index)));
    }

    private void confirmRefund(Order order,int line) {
        new AlertDialog.Builder(app).setTitle(order.line(line).product().name)
            .setMessage("Hoàn "+money(order.actual(line))+" vào ví khách và khấu trừ vào số dư sạp "+order.assignedShop(line)+".")
            .setNegativeButton("Hủy",null).setPositiveButton("Xác nhận hoàn",(dialog,button) -> {
                orders.resolveComplaint(order,line,true);
                app.refresh();
            }).show();
    }

    // hiển thị số dư chờ chi sau hoa hồng và các khoản hoàn
    public void payouts() {
        ui.hero(app.slot(R.id.hero),"Đối soát mẫu","Chi trả gian hàng",
            "Tiền hàng sau cân, hoa hồng theo đơn và khoản hoàn đã duyệt.",R.drawable.ic_card);
        Map<String,DemoOrders.Payout> byShop=orders.payouts();
        LinearLayout items=app.slot(R.id.items);
        if(byShop.isEmpty()) ui.note(ui.card(items),"Đơn đã giao sẽ xuất hiện để đối soát.");
        for(Map.Entry<String,DemoOrders.Payout> entry:byShop.entrySet()) {
            String shop=entry.getKey();
            DemoOrders.Payout summary=entry.getValue();
            LinearLayout card=ui.card(items);
            ui.title(card,shop);
            ui.note(card,summary.pendingCount()+" đơn chờ chi · "+summary.paidCount()+" đơn đã ghi chi");
            if(summary.pendingCount()>0 || summary.refund()>0) {
                ui.price(card,"Tiền hàng",summary.gross(),false);
                ui.price(card,"Hoa hồng",summary.fee(),false);
                ui.price(card,"Khấu trừ hoàn",summary.refund(),false);
                ui.price(card,"Số dư chờ chi",summary.balance(),true);
                if(summary.balance()<0) ui.note(card,"Số dư âm sẽ được khấu trừ vào các đơn tiếp theo.");
            }
            if(summary.canPay()) {
                ui.button(card,"Ghi nhận chi trả mẫu",() -> new AlertDialog.Builder(app).setTitle(shop)
                    .setMessage("Ghi nhận chi trả "+money(summary.balance())+" sau khấu trừ.")
                    .setNegativeButton("Hủy",null).setPositiveButton("Ghi nhận",(dialog,button) -> {
                        orders.recordPayout(shop);
                        app.refresh();
                    }).show());
            }
        }
    }

    private Field integer(LinearLayout target,String label,int value,int limit) {
        return ui.field(target,label,Integer.toString(value),TK_NUM,limit,false);
    }
    private Field decimal(LinearLayout target,String label,int value) {
        return ui.field(target,label,value/10+"."+value%10,TK_DECIMAL,5,false);
    }
    private void watch(Runnable validate,Field... fields) {
        for(Field field:fields) ui.watch(field.entry,value -> validate.run());
        validate.run();
    }
    private static int tenths(String value) {
        try { return new BigDecimal(value.replace(',','.')).movePointRight(1).intValueExact(); }
        catch(IllegalArgumentException | ArithmeticException error) { return -1; }
    }
    private static boolean time(String value) { return value.matches("(?:[01]\\d|2[0-3]):[0-5]\\d"); }
}
