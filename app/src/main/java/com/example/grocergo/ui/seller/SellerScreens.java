package com.example.grocergo.ui.seller;

import android.text.InputType;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.MainActivity;
import com.example.grocergo.R;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.ui.common.MarketViews.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import static com.example.grocergo.MainActivity.Page.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.visible;
import static com.example.grocergo.util.Formatters.*;

public final class SellerScreens {
    private final MainActivity app;
    private final MarketViews ui;
    private final DemoStore data;

    public SellerScreens(MainActivity app) { this.app = app; ui = app.ui; data = app.data; }

    public void seller() {
        Order order = app.order();
        ui.hero(app.slot(R.id.hero), "Gian hàng", order.code(), "Mỗi sạp chuẩn bị phần hàng được giao.", R.drawable.ic_shop);
        LinearLayout items = app.slot(R.id.items);
        for (int i = 0; i < order.stops.size(); i++) {
            int index = i;
            Stop stop = order.stops.get(i);
            ui.link(items, stop.shop, stop.state.label + " · " + stop.lines.size() + " dòng món", R.drawable.ic_order, () -> {
                app.stopIndex = index; app.navigate(SELLER_DETAIL);
            });
        }
        LinearLayout tools = app.slot(R.id.tools);
        ui.heading(tools, "Quản lý gian hàng", "", null);
        ui.link(tools, "Hồ sơ và giờ bán", "Xác minh sạp và cấu hình giờ chuẩn bị", R.drawable.ic_shop, () -> app.navigate(SELLER_PROFILE));
        ui.link(tools, "Danh mục và tồn kho", "Thêm, sửa món hoặc cập nhật còn hàng", R.drawable.ic_list, () -> app.navigate(SELLER_CATALOG));
        ui.link(tools, "Tiền hàng và chi trả", "Xem doanh thu và hoa hồng mẫu", R.drawable.ic_card, () -> app.navigate(SELLER_EARNINGS));
    }

    public void sellerDetail(boolean weighing) {
        Order order = app.order();
        final int index = app.stopIndex;
        Stop stop = order.stops.get(index);
        ui.hero(app.slot(R.id.hero), "Đơn mẫu " + order.code(), stop.shop, stop.state.label + " · " + order.window(), R.drawable.ic_shop);
        LinearLayout items = app.slot(R.id.items), tools = app.slot(R.id.tools);
        if (!weighing) ui.heading(items, "Đơn của sạp", "", null);
        for (int i : stop.lines) {
            LinearLayout card = ui.card(items);
            ui.food(card, order.lines.get(i), stop.state.ready() ? order.weights[i] : 0);
            if (order.proofs[i] && stop.state.ready()) ui.badge(card, "Có ảnh cân mẫu");
            if (!weighing && order.canReportStock(index, i)) {
                ui.button(card, "Báo hết hàng", () -> {
                    order.reportStock(index, i);
                    data.save();
                    app.navigate(SELLER);
                }, true);
            }
        }
        switch (stop.state) {
            case PENDING:
                ui.note(ui.card(tools), "Kiểm tra danh sách món rồi nhận đơn để bắt đầu cân.");
                ui.button(tools, "Nhận đơn", () -> { order.accept(index); app.changed(); });
                break;
            case ACCEPTED:
                if (weighing) {
                    items.removeAllViews();
                    weighForm(order, index, items, tools);
                } else {
                    ui.button(tools, "Cân hàng", () -> app.navigate(SELLER_WEIGH));
                }
                break;
            case READY: ui.note(ui.card(tools), "Đã chốt cân. Tài xế sẽ thấy món ở điểm lấy này."); break;
            case PICKED: ui.note(ui.card(tools), "Tài xế đã nhận đủ các món của sạp."); break;
        }
    }

    private void weighForm(Order order, int stop, LinearLayout items, LinearLayout tools) {
        ui.button(tools, "Điền cân mẫu", () -> { order.sampleWeights(stop); app.changed(); }, true);
        LinearLayout footer = app.actionFooter();
        TextView holdNotice = ui.body(footer, "Tổng dự kiến vượt khoản tạm giữ mẫu. Chưa thể chốt đơn.");
        Button ready = ui.button(footer, "Báo sẵn sàng lấy", () -> {
            if (order.canReady(stop)) {
                order.markReady(stop);
                data.save();
                app.navigate(SELLER);
            }
        });
        Runnable updateReady = () -> {
            visible(holdNotice, order.exceedsHold());
            ready.setEnabled(order.canReady(stop));
        };
        for (int index : order.stops.get(stop).lines) {
            Line line = order.lines.get(index);
            LinearLayout card = ui.card(items);
            ui.food(card, line, 0);
            Field field = ui.field(card, "Cân thực tế (g)", order.weights[index] > 0 ? String.valueOf(order.weights[index]) : "",
                InputType.TYPE_CLASS_NUMBER, 6, false);
            Runnable hint = () -> {
                int grams = order.weights[index];
                boolean valid = line.validWeight(grams);
                String range = line.minWeight() + "–" + line.maxWeight() + " g";
                String detail;
                if (valid) detail = "Tiền theo cân: " + money(line.priceAt(grams));
                else if (line.minWeight() == line.maxWeight()) detail = "Hàng đóng gói: nhập " + line.minWeight() + " g.";
                else if (grams > 0) detail = "Cân lệch quá 10% · Chờ xử lý. Khoảng tự chốt: " + range + ".";
                else detail = "Khoảng tự chốt: " + range + ".";
                field.helper(detail, grams > 0 && !valid, ui.color(R.color.muted));
            };
            hint.run();
            ui.watch(field.entry, text -> {
                order.weigh(stop, index, number(text));
                data.save();
                hint.run();
                updateReady.run();
            });
            ui.photoButton(card, "ảnh cân mẫu", order.proofs[index], attached -> {
                order.proofs[index] = attached;
                data.save();
            });
        }
        updateReady.run();
    }

    public void profile() {
        String[] values = data.sellerProfile;
        String[] names = {"Tên sạp", "Chợ / số sạp", "Giờ chốt đơn", "Giờ chuẩn bị xong"};
        ui.hero(app.slot(R.id.hero), "Hồ sơ dùng thử", values[0], "Xác minh sạp mẫu đã hoàn tất.", R.drawable.ic_shop);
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

    public void catalog() {
        ui.button(app.slot(R.id.tools), "Thêm món", () -> { app.editingListing = -1; app.navigate(SELLER_EDIT); });
        LinearLayout items = app.slot(R.id.items);
        for (Listing listing : data.listings) {
            LinearLayout card = ui.card(items);
            ui.title(card, listing.name);
            ui.note(card, money(listing.price) + " / " + weight(listing.grams));
            if (!listing.prep.isEmpty()) ui.note(card, "Sơ chế: " + listing.prep);
            LinearLayout row = ui.row(card, 0);
            ui.smallAction(row, "Sửa", () -> { app.editingListing = listing.id; app.navigate(SELLER_EDIT); });
            ui.smallAction(row, listing.available ? "Còn hàng · Tắt" : "Hết hàng · Bật", () -> {
                listing.available = !listing.available; app.changed();
            });
        }
    }

    public void editListing() {
        Listing listing = data.listing(app.editingListing);
        ui.hero(app.slot(R.id.hero), "Danh mục gian hàng", listing == null ? "Thêm món" : "Sửa món",
            "Cập nhật giá, khối lượng mỗi phần và tùy chọn sơ chế.", R.drawable.ic_shop);
        LinearLayout card = ui.card(app.slot(R.id.items));
        Field name = ui.field(card, "Tên món", listing == null ? "" : listing.name, InputType.TYPE_CLASS_TEXT, 50, false);
        Field price = ui.field(card, "Giá (đ)", listing == null ? "" : String.valueOf(listing.price), InputType.TYPE_CLASS_NUMBER, 7, false);
        Field weight = ui.field(card, "Khối lượng mỗi phần (g)", listing == null ? "" : String.valueOf(listing.grams), InputType.TYPE_CLASS_NUMBER, 5, false);
        Field prep = ui.field(card, "Tùy chọn sơ chế", listing == null ? "" : listing.prep, InputType.TYPE_CLASS_TEXT, 150, false);
        Button save = ui.button(card, "Lưu món", () -> {
            int grams = number(weight.value()), amount = number(price.value());
            if (listing == null) {
                int id = 0; for (Listing entry : data.listings) id = Math.max(id, entry.id);
                data.listings.add(new Listing(id + 1, name.value(), amount, grams, prep.value(), true));
            } else {
                listing.name = name.value(); listing.price = amount; listing.grams = grams; listing.prep = prep.value();
            }
            data.save(); app.navigate(SELLER_CATALOG);
        });
        Runnable validate = () -> save.setEnabled(!name.value().isEmpty() && number(price.value()) > 0 && number(weight.value()) > 0);
        for (Field field : new Field[]{name, price, weight}) ui.watch(field.entry, v -> validate.run());
        validate.run();
    }

    public void earnings() {
        Map<String, Integer> totals = new LinkedHashMap<>();
        int count = 0, gross = 0;
        for (Order order : data.orders) if (order.delivered) {
            count++;
            for (int i = 0; i < order.lines.size(); i++) {
                if (order.cancelledLines[i]) continue;
                int price = order.actual(i);
                gross += price;
                String shop = order.assignedShops[i];
                totals.put(shop, totals.getOrDefault(shop, 0) + price);
            }
        }
        int fee = gross / 20;
        ui.hero(app.slot(R.id.hero), "Đối soát mẫu", money(gross - fee), count + " đơn đã hoàn tất · Hoa hồng mẫu 5%", R.drawable.ic_card);
        LinearLayout card = ui.card(app.slot(R.id.items));
        ui.title(card, "Theo gian hàng");
        for (Map.Entry<String, Integer> entry : totals.entrySet()) ui.price(card, entry.getKey(), entry.getValue(), false);
        ui.divider(card); ui.price(card, "Hoa hồng", fee, false); ui.price(card, "Dự kiến chi trả", gross - fee, true);
    }
}
