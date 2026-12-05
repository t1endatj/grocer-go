package com.example.grocergo.model;

import com.example.grocergo.R;
import com.example.grocergo.service.ShippingCalculator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import static com.example.grocergo.util.Formatters.weight;

public final class MarketData {
    public static final String[] DEPARTMENTS = {"Tất cả", "Rau quả", "Thịt cá", "Đồ khô"};
    public static final String[] SLOTS = {"08:30 – 09:30", "10:30 – 11:45", "16:00 – 17:30"};
    public static final String[] PAYMENT = {"Ví đi chợ", "Thẻ Visa •••• 2486"};
    public static final String[] STOCK = {"Tìm sạp khác", "Bỏ món hết hàng"};

    public static final class Product {
        public final int id, department, image, price, grams;
        public final String name, shop, origin, storage, description;
        public final String[] preparation;
        public final int[] fee;

        public Product(int id, String name, int department, int image, int price, int grams, String shop,
                       String origin, String storage, String description, String[] preparation, int[] fee) {
            this.id = id;
            this.name = name;
            this.department = department;
            this.image = image;
            this.price = price;
            this.grams = grams;
            this.shop = shop;
            this.origin = origin;
            this.storage = storage;
            this.description = description;
            this.preparation = preparation;
            this.fee = fee;
        }
    }

    public static final List<Product> CATALOG = Arrays.asList(
        new Product(1, "Dưa leo baby", 1, R.drawable.market_cucumber, 18000, 500, "Sạp Rau Cô Lan", "Đà Lạt, Lâm Đồng", "Ngăn mát tủ lạnh", "Dưa leo trái nhỏ, vỏ mỏng và giòn. Hợp ăn tươi, làm salad hoặc ăn kèm món nướng.", new String[]{"Để nguyên"}, new int[]{0}),
        new Product(2, "Cà chua bi", 1, R.drawable.market_tomato, 26000, 500, "Sạp Rau Cô Lan", "Đơn Dương, Lâm Đồng", "Nơi thoáng mát", "Cà chua bi chín đỏ, vị chua ngọt nhẹ. Dùng cho salad, sốt mì hoặc nướng cùng rau củ.", new String[]{"Để nguyên"}, new int[]{0}),
        new Product(3, "Đùi gà tươi", 2, R.drawable.market_chicken, 48000, 500, "Sạp Gà Bà Năm", "Đồng Nai", "Bảo quản lạnh", "Đùi gà còn da, thích hợp để chiên giòn, kho gừng hoặc nướng.", new String[]{"Để nguyên", "Chặt miếng"}, new int[]{0, 3000}),
        new Product(4, "Cá chẽm tươi", 2, R.drawable.market_fish, 69000, 500, "Sạp Cá Anh Tư", "Bà Rịa", "Bảo quản lạnh", "Cá chẽm thịt trắng, thích hợp hấp gừng, kho hoặc nướng.", new String[]{"Để nguyên", "Đánh vảy", "Làm sạch"}, new int[]{0, 3000, 5000}),
        new Product(5, "Bơ Hass", 1, R.drawable.market_avocado, 39000, 500, "Sạp Rau Cô Lan", "Đắk Lắk", "Để ở nhiệt độ phòng đến khi chín", "Bơ Hass có thịt mịn và béo nhẹ. Dùng làm sinh tố, trộn salad hoặc phết bánh mì.", new String[]{"Để nguyên"}, new int[]{0}),
        new Product(6, "Gạo thơm", 3, R.drawable.market_rice, 32000, 1000, "Tiệm Gạo Hương Đồng", "Đồng bằng sông Cửu Long", "Đậy kín, để nơi khô ráo", "Gạo hạt dài, cơm mềm và thơm nhẹ. Bán theo gói 1 kg.", new String[]{"Để nguyên"}, new int[]{0})
    );

    public static Product product(int id) {
        for (Product product : CATALOG) if (product.id == id) return product;
        throw new IllegalArgumentException("Unknown product " + id);
    }

    public static List<String> shops() {
        List<String> result = new ArrayList<>();
        for (Product product : CATALOG) if (!result.contains(product.shop)) result.add(product.shop);
        return result;
    }

    public static final class Line {
        public static final int MAX_QUANTITY = 99;
        public final int productId, prep;
        public int quantity;

        public Line(int productId, int prep, int quantity) {
            Product item = MarketData.product(productId);
            if (prep < 0 || prep >= item.preparation.length || quantity < 1 || quantity > MAX_QUANTITY)
                throw new IllegalArgumentException("Invalid cart line");
            this.productId = productId;
            this.prep = prep;
            this.quantity = quantity;
        }

        public Product product() { return MarketData.product(productId); }
        public int grams() { return product().grams * quantity; }
        public int itemPrice() { return product().price * quantity; }
        public int prepFee() { return product().fee[prep] * quantity; }
        public int price() { return itemPrice() + prepFee(); }
        public int priceAt(int actual) {
            return (int) ((product().price * (long) actual + product().grams / 2) / product().grams) + prepFee();
        }
        public int minWeight() { return product().department == 3 ? grams() : grams() * 90 / 100; }
        public int maxWeight() { return product().department == 3 ? grams() : grams() * 110 / 100; }
        public int sampleWeight() { return product().department == 3 ? grams() : grams() + grams() / 20; }
        public boolean validWeight(int grams) { return grams >= minWeight() && grams <= maxWeight(); }
        public String describe(int actual) {
            return (actual > 0 ? "Cân " + weight(actual) : weight(grams()))
                + (product().preparation.length > 1 ? " · " + product().preparation[prep] : "");
        }
    }

    public static final class Address {
        public final String name, street;
        public final int tenths;
        public Address(String name, String street, int tenths) {
            this.name = name;
            this.street = street;
            this.tenths = tenths;
        }
    }

    public static final class Listing {
        public final int id;
        public String name, prep;
        public int price, grams;
        public boolean available;
        public Listing(int id, String name, int price, int grams, String prep, boolean available) {
            this.id = id;
            this.name = name;
            this.price = price;
            this.grams = grams;
            this.prep = prep;
            this.available = available;
        }
    }

    public enum StopState {
        PENDING("Chờ nhận đơn"), ACCEPTED("Đang soạn"), READY("Sẵn sàng lấy"), PICKED("Đã lấy");
        public final String label;
        StopState(String label) { this.label = label; }
        public boolean ready() { return this == READY || this == PICKED; }
    }

    public enum Stage {
        PLACED("Đã nhận", "Đã nhận đơn", "Đơn của bạn đang được chuyển đến các sạp."),
        PREPARING("Soạn hàng", "Các sạp đang soạn hàng", "Từng sạp chuẩn bị món theo số lượng và cách sơ chế đã chọn."),
        COLLECTING("Gom món", "Tài xế đang gom món", "Tài xế ghé các điểm lấy để gom hàng vào một chuyến."),
        DELIVERING("Đang giao", "Đang giao đến bạn", "Các món đã được lấy và đang trên đường giao."),
        DELIVERED("Đã giao", "Đã giao hàng", "Các món trong đơn đã được bàn giao."),
        CANCELLED("Đã hủy", "Đơn đã hủy", "Tất cả các món trong đơn đều hết hàng.");
        public final String label, title, detail;
        Stage(String label, String title, String detail) {
            this.label = label;
            this.title = title;
            this.detail = detail;
        }
    }

    public enum ComplaintStatus {
        PENDING("Chờ duyệt"), APPROVED("Đã duyệt hoàn tiền mẫu"), REJECTED("Đã từ chối");
        public final String label;
        ComplaintStatus(String label) { this.label = label; }
    }

    public static final class FeePolicy {
        public static final FeePolicy DEFAULT = new FeePolicy(15000, 20, 4000, 3000, 5000);
        public final int base, includedTenths, perKm, perStop, parking;
        public FeePolicy(int base, int includedTenths, int perKm, int perStop, int parking) {
            this.base = base;
            this.includedTenths = includedTenths;
            this.perKm = perKm;
            this.perStop = perStop;
            this.parking = parking;
        }
    }

    public static final class Stop {
        public final String shop;
        public final List<Integer> lines;
        public StopState state = StopState.PENDING;
        public int rating;
        public Stop(String shop, List<Integer> lines) {
            this.shop = shop;
            this.lines = lines;
        }
    }

    public static final class Order {
        public final int number, slot, stock, payment;
        public final Address address;
        public final FeePolicy fees;
        public final List<Line> lines = new ArrayList<>();
        public final List<Stop> stops = new ArrayList<>();
        public final int[] weights;
        public final boolean[] proofs;
        public final String[] assignedShops;
        public final boolean[] cancelledLines;
        public boolean claimed, delivered, incidentPhoto, complaintPhoto;
        public String incident = "", reply = "", complaint = "";
        public String dispatchDriver = "";
        public ComplaintStatus complaintStatus = ComplaintStatus.PENDING;
        public int refundLine = -1, refundAmount;
        public final Set<String> paidShops = new LinkedHashSet<>();
        public int driverRating;

        public Order(int number, List<Line> lines, Address address, int slot, int stock, int payment, FeePolicy fees) {
            this.number = number;
            this.address = address;
            this.slot = slot;
            this.stock = stock;
            this.payment = payment;
            this.fees = fees;
            for (Line line : lines) this.lines.add(new Line(line.productId, line.prep, line.quantity));
            int count = lines.size();
            weights = new int[count];
            proofs = new boolean[count];
            assignedShops = new String[count];
            cancelledLines = new boolean[count];
            for (int i = 0; i < count; i++) assignedShops[i] = lines.get(i).product().shop;
            rebuildStops();
        }

        public String code() { return "#DC" + number; }
        public String window() { return "Ngày mai · " + SLOTS[slot]; }
        public String otp() { return String.format(Locale.ROOT, "%04d", number * 37L % 10000); }
        public int readyCount() { int n = 0; for (Stop stop : stops) if (stop.state.ready()) n++; return n; }
        public int pickedCount() { int n = 0; for (Stop stop : stops) if (stop.state == StopState.PICKED) n++; return n; }
        public boolean allReady() { return !stops.isEmpty() && readyCount() == stops.size(); }
        public int nextPickup() {
            for (int i = 0; i < stops.size(); i++) if (stops.get(i).state != StopState.PICKED) return i;
            return -1;
        }
        public Stage stage() {
            if (stops.isEmpty()) return Stage.CANCELLED;
            if (delivered) return Stage.DELIVERED;
            if (claimed) return nextPickup() == -1 ? Stage.DELIVERING : Stage.COLLECTING;
            for (Stop stop : stops) if (stop.state != StopState.PENDING) return Stage.PREPARING;
            return Stage.PLACED;
        }
        public boolean canReady(int stop) {
            if (stops.get(stop).state != StopState.ACCEPTED) return false;
            for (int line : stops.get(stop).lines) {
                if (!lines.get(line).validWeight(weights[line])) return false;
            }
            return !exceedsHold();
        }
        public void accept(int stop) { if (stops.get(stop).state == StopState.PENDING) stops.get(stop).state = StopState.ACCEPTED; }
        public void weigh(int stop, int line, int grams) {
            if (stops.get(stop).state == StopState.ACCEPTED && stops.get(stop).lines.contains(line)) {
                weights[line] = grams;
            }
        }
        public void sampleWeights(int stop) {
            for (int i : stops.get(stop).lines) weigh(stop, i, lines.get(i).sampleWeight());
        }
        public void markReady(int stop) { if (canReady(stop)) stops.get(stop).state = StopState.READY; }
        public void claim() { if (allReady()) claimed = true; }
        public void pickup(int stop) {
            if (stage() == Stage.COLLECTING && nextPickup() == stop && stops.get(stop).state == StopState.READY)
                stops.get(stop).state = StopState.PICKED;
        }
        public void handoff(String otp) { if (stage() == Stage.DELIVERING && otp().equals(otp)) delivered = true; }
        public int actual(int line) { return lines.get(line).priceAt(weights[line]); }
        public int total() {
            Quote quote = currentQuote();
            if (!allReady()) return quote.total();
            int price = quote.delivery;
            for (int i = 0; i < lines.size(); i++) if (!cancelledLines[i]) price += actual(i);
            return price;
        }
        public int hold() { return quote(lines, address, fees).hold(); }
        public int parkingAllowance() {
            for (Stop stop : stops) if (stop.shop.startsWith("Sạp ")) return fees.parking;
            return 0;
        }
        public Quote currentQuote() {
            List<Line> active = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) if (!cancelledLines[i]) active.add(lines.get(i));
            return quote(active, address, stops.size(), fees);
        }
        public boolean changedShop(int line) { return !assignedShops[line].equals(lines.get(line).product().shop); }
        public boolean canReportStock(int stop, int line) {
            Stop pickup = stops.get(stop);
            return !claimed && !pickup.state.ready() && pickup.lines.contains(line);
        }
        public void reportStock(int stop, int line) {
            if (!canReportStock(stop, line)) return;
            weights[line] = 0;
            proofs[line] = false;
            if (stock == 1 || changedShop(line)) {
                cancelledLines[line] = true;
            } else {
                assignedShops[line] = backupShop(lines.get(line).product());
            }
            rebuildStops();
        }
        public void rebuildStops() {
            Map<String, Stop> previous = new LinkedHashMap<>();
            for (Stop stop : stops) previous.put(stop.shop, stop);
            Map<String, List<Integer>> active = new LinkedHashMap<>();
            for (int i = 0; i < lines.size(); i++) {
                if (!cancelledLines[i]) active.computeIfAbsent(assignedShops[i], shop -> new ArrayList<>()).add(i);
            }
            stops.clear();
            for (Map.Entry<String, List<Integer>> entry : active.entrySet()) {
                Stop stop = new Stop(entry.getKey(), entry.getValue());
                Stop old = previous.get(stop.shop);
                if (old != null) {
                    stop.state = old.state.ready() && !old.lines.equals(stop.lines) ? StopState.ACCEPTED : old.state;
                    stop.rating = old.rating;
                }
                stops.add(stop);
            }
        }
        public boolean exceedsHold() {
            int total = currentQuote().delivery;
            for (Stop stop : stops) {
                for (int index : stop.lines) {
                    Line line = lines.get(index);
                    boolean useWeight = stop.state.ready() || line.validWeight(weights[index]);
                    total += useWeight ? actual(index) : line.price();
                }
            }
            return total > hold();
        }
    }

    public static final class Quote {
        public final int goods, prep, distance, stops, delivery;
        public Quote(int goods, int prep, int distance, int stops, int delivery) {
            this.goods = goods;
            this.prep = prep;
            this.distance = distance;
            this.stops = stops;
            this.delivery = delivery;
        }
        public int total() { return goods + prep + delivery; }
        public int hold() { return (int) ((total() * 115L + 99) / 100); }
        public String route() { return distance / 10 + "," + distance % 10 + " km · " + stops + " điểm lấy"; }
    }

    private static Map<String, List<Integer>> grouped(List<Line> lines) {
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++)
            groups.computeIfAbsent(lines.get(i).product().shop, key -> new ArrayList<>()).add(i);
        return groups;
    }

    public static Quote quote(List<Line> lines, Address address, FeePolicy fees) {
        return quote(lines, address, grouped(lines).size(), fees);
    }

    private static Quote quote(List<Line> lines, Address address, int stops, FeePolicy fees) {
        int goods = 0, prep = 0;
        for (Line line : lines) { goods += line.itemPrice(); prep += line.prepFee(); }
        int distance = ShippingCalculator.tripDistance(address, stops);
        int fee = ShippingCalculator.tripFee(address, stops, fees);
        return new Quote(goods, prep, distance, stops, fee);
    }

    private static String backupShop(Product product) {
        if (product.department == 1) return "Sạp Rau Cô Mai";
        if (product.department == 3) return "Tiệm Gạo Chợ Mới";
        return product.id == 3 ? "Sạp Gà Cô Hạnh" : "Sạp Cá Chú Sáu";
    }

    public static Order seedOrder(Address address) {
        Order order = new Order(1000, Arrays.asList(new Line(1, 0, 1), new Line(4, 2, 1)), address, 0, 0, 0, FeePolicy.DEFAULT);
        order.weights[0] = 515;
        order.weights[1] = 525;
        for (Stop stop : order.stops) stop.state = StopState.PICKED;
        order.claimed = true;
        order.delivered = true;
        return order;
    }

    private MarketData() {}
}
