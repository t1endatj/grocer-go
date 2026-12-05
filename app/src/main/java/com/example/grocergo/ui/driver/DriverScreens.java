package com.example.grocergo.ui.driver;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.MarketViews.Field;
import java.util.function.IntSupplier;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.util.Formatters.money;

public final class DriverScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;

    public DriverScreens(MainActivity app) { this.app = app; ui = app.ui; data = app.data; }

    public void driver() {
        Order order = app.order();
        String heading = order.allReady() && !order.claimed ? "Có chuyến mới" : order.stage().title;
        ui.hero(app.slot(R.id.hero), "Chuyến " + order.code(), heading,
            order.readyCount() + "/" + order.stops.size() + " sạp đã chuẩn bị xong", R.drawable.ic_truck);
        LinearLayout list = ui.card(app.slot(R.id.items));
        if (!order.dispatchDriver.isEmpty()) ui.note(list, "Tài xế phụ trách: " + order.dispatchDriver);
        if (order.parkingAllowance() > 0) ui.price(list, "Hỗ trợ gửi xe", order.parkingAllowance(), false);
        if (order.claimed) ui.button(list, "Mở tuyến giao", () -> app.navigate(DRIVER_ROUTE));
        else if (order.stage() != Stage.CANCELLED)
            ui.button(list, "Nhận chuyến", () -> {
                order.claim();
                if (order.claimed && order.dispatchDriver.isEmpty()) order.dispatchDriver = data.driverProfile[0];
                data.save(); app.navigate(DRIVER_ROUTE);
            }).setEnabled(order.allReady());
        LinearLayout tools = app.slot(R.id.tools);
        ui.link(tools, "Hồ sơ tài xế", "Giấy tờ, phương tiện và ký quỹ mẫu", R.drawable.ic_user, () -> app.navigate(DRIVER_PROFILE));
        ui.link(tools, "Lịch sử và thu nhập", "Xem các chuyến đã bàn giao", R.drawable.ic_clock, () -> app.navigate(DRIVER_HISTORY));
    }

    public void route() {
        Order order = app.order();
        Stage stage = order.stage();
        Quote quote = order.currentQuote();
        ui.hero(app.slot(R.id.hero), "Chuyến " + order.code(), stage.title, quote.route() + " · " + order.window(), R.drawable.ic_truck);
        LinearLayout tools = app.slot(R.id.tools), items = app.slot(R.id.items);
        if (stage == Stage.DELIVERING || stage == Stage.DELIVERED)
            ui.link(tools, "Bàn giao", order.address.street, R.drawable.ic_pin, () -> app.navigate(DRIVER_HANDOFF));
        if (order.claimed && !order.delivered)
            ui.link(tools, "Báo sự cố", "Gửi thông tin cho khách hàng", R.drawable.ic_chat, () -> app.navigate(DRIVER_INCIDENT));
        ui.heading(items, "Điểm lấy hàng · " + order.pickedCount() + "/" + order.stops.size(), "", null);
        for (int i = 0; i < order.stops.size(); i++) {
            int index = i;
            Stop stop = order.stops.get(i);
            LinearLayout card = ui.card(items);
            ui.title(card, "Điểm " + (i + 1) + " · " + stop.shop);
            ui.badge(card, stop.state.label);
            for (int line : stop.lines) ui.food(card, order.lines.get(line), stop.state.ready() ? order.weights[line] : 0);
            if (stage == Stage.COLLECTING && i == order.nextPickup()) {
                ui.button(card, "Xác nhận đã lấy đủ hàng", () -> {
                    order.pickup(index); data.save();
                    if (order.stage() == Stage.DELIVERING) app.render(0); else app.refresh();
                });
            }
        }
    }

    public void handoff() {
        Order order = app.order();
        ui.hero(app.slot(R.id.hero), "Chuyến " + order.code(), order.delivered ? "Đã giao hàng" : "Giao đến khách", order.window(), R.drawable.ic_truck);
        LinearLayout card = ui.card(app.slot(R.id.items));
        ui.title(card, order.address.street);
        if (order.delivered) { ui.badge(card, "Đã xác nhận bàn giao"); return; }
        Field code = ui.field(card, "Mã giao mẫu", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, 4, false);
        Button confirm = ui.button(card, "Xác nhận đã giao", () -> { order.handoff(code.value()); app.changed(); });
        confirm.setEnabled(false);
        code.helper("Xem mã ở tab Khách hàng của cùng đơn.", false, ui.color(R.color.muted));
        ui.watch(code.entry, value -> {
            boolean valid = order.otp().equals(value);
            confirm.setEnabled(valid);
            boolean invalid = value.length() == 4 && !valid;
            code.helper(invalid ? "Mã giao chưa đúng." : "Xem mã ở tab Khách hàng của cùng đơn.", invalid, ui.color(R.color.muted));
        });
    }

    public void driverIncident() {
        Order order = app.order();
        ui.hero(app.slot(R.id.hero), "Chuyến " + order.code(), "Thông báo cho khách", "Mô tả sự cố tại điểm lấy hoặc trên tuyến giao.", R.drawable.ic_chat);
        LinearLayout card = ui.card(app.slot(R.id.items));
        if (!order.incident.isEmpty()) {
            ui.title(card, "Đã gửi"); ui.body(card, order.incident);
            if (order.incidentPhoto) ui.badge(card, "Có ảnh sự cố mẫu");
            ui.note(card, order.reply.isEmpty() ? "Đang chờ khách phản hồi." : order.reply);
            return;
        }
        String[] options = {"Thiếu món", "Hàng lỗi", "Sạp chậm"};
        boolean[] photo = {false};
        IntSupplier reason = ui.choiceButton(card, "Loại sự cố", options);
        Field detail = ui.field(card, "Mô tả sự cố", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 160, true);
        ui.photoButton(card, "ảnh mẫu", false, attached -> photo[0] = attached);
        Button send = ui.button(card, "Gửi báo cáo mẫu", () -> {
            order.incident = options[reason.getAsInt()] + " · " + detail.value(); order.incidentPhoto = photo[0]; app.changed();
        });
        send.setEnabled(false);
        ui.watch(detail.entry, value -> send.setEnabled(!detail.value().isEmpty()));
    }

    public void profile() {
        String[] values = data.driverProfile;
        String[] names = {"Tên tài xế", "Biển số", "Phương tiện"};
        ui.hero(app.slot(R.id.hero), "Hồ sơ dùng thử", values[0], "Đã xác minh giấy tờ và ký quỹ mẫu.", R.drawable.ic_truck);
        LinearLayout card = ui.card(app.slot(R.id.items));
        Field[] fields = new Field[values.length];
        for (int i = 0; i < fields.length; i++) fields[i] = ui.field(card, names[i], values[i], InputType.TYPE_CLASS_TEXT, 50, false);
        Button save = ui.button(card, "Lưu hồ sơ", () -> {
            for (int i = 0; i < fields.length; i++) values[i] = fields[i].value();
            data.save(); app.back();
        });
        Runnable validate = () -> {
            boolean valid = true;
            for (Field field : fields) valid &= !field.value().isEmpty();
            save.setEnabled(valid);
        };
        for (Field field : fields) ui.watch(field.entry, v -> validate.run());
        validate.run();
    }

    public void history() {
        int count = 0, sum = 0;
        for (Order order : data.orders) if (order.delivered) { count++; sum += order.currentQuote().delivery + order.parkingAllowance(); }
        ui.hero(app.slot(R.id.hero), "Thu nhập chuyến mẫu", money(sum), count + " chuyến đã giao · Gồm hỗ trợ gửi xe", R.drawable.ic_card);
        LinearLayout items = app.slot(R.id.items);
        for (Order order : data.orders) if (order.delivered)
            ui.link(items, "Chuyến " + order.code(), order.address.name + " · Đã giao", R.drawable.ic_truck,
                () -> app.openOrder(order.number, DRIVER_ROUTE));
    }
}
