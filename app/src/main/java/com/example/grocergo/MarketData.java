package com.example.grocergo;

import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class MarketData {
    static final String[] DEPARTMENTS = {"Tất cả", "Rau quả", "Thịt cá", "Đồ khô"};
    static final String[] SLOTS = {"08:30 – 09:30", "10:30 – 11:45", "16:00 – 17:30"};
    static final String[] PAYMENT = {"Ví đi chợ", "Thẻ Visa •••• 2486"};
    static final String[] STOCK = {"Tìm sạp khác", "Bỏ món hết hàng"};

    static final class Product {
        final int id, department, image, price, grams;
        final String name, shop, origin, storage, description;
        final String[] preparation;
        final int[] fee;
        Product(int id, String name, int department, int image, int price, int grams, String shop,
                String origin, String storage, String description, String[] preparation, int[] fee) {
            this.id=id; this.name=name; this.department=department; this.image=image; this.price=price; this.grams=grams;
            this.shop=shop; this.origin=origin; this.storage=storage; this.description=description;
            this.preparation=preparation; this.fee=fee;
        }
    }

    static final List<Product> CATALOG = Arrays.asList(
        new Product(1,"Dưa leo baby",1,R.drawable.market_cucumber,18000,500,"Sạp Rau Cô Lan","Đà Lạt, Lâm Đồng","Ngăn mát tủ lạnh","Dưa leo trái nhỏ, vỏ mỏng và giòn. Hợp ăn tươi, làm salad hoặc ăn kèm món nướng.",new String[]{"Để nguyên"},new int[]{0}),
        new Product(2,"Cà chua bi",1,R.drawable.market_tomato,26000,500,"Sạp Rau Cô Lan","Đơn Dương, Lâm Đồng","Nơi thoáng mát","Cà chua bi chín đỏ, vị chua ngọt nhẹ. Dùng cho salad, sốt mì hoặc nướng cùng rau củ.",new String[]{"Để nguyên"},new int[]{0}),
        new Product(3,"Đùi gà tươi",2,R.drawable.market_chicken,48000,500,"Sạp Gà Bà Năm","Đồng Nai","Bảo quản lạnh","Đùi gà còn da, thích hợp để chiên giòn, kho gừng hoặc nướng.",new String[]{"Để nguyên","Chặt miếng"},new int[]{0,3000}),
        new Product(4,"Cá chẽm tươi",2,R.drawable.market_fish,69000,500,"Sạp Cá Anh Tư","Bà Rịa","Bảo quản lạnh","Cá chẽm thịt trắng, thích hợp hấp gừng, kho hoặc nướng.",new String[]{"Để nguyên","Đánh vảy","Làm sạch"},new int[]{0,3000,5000}),
        new Product(5,"Bơ Hass",1,R.drawable.market_avocado,39000,500,"Sạp Rau Cô Lan","Đắk Lắk","Để ở nhiệt độ phòng đến khi chín","Bơ Hass có thịt mịn và béo nhẹ. Dùng làm sinh tố, trộn salad hoặc phết bánh mì.",new String[]{"Để nguyên"},new int[]{0}),
        new Product(6,"Gạo thơm",3,R.drawable.market_rice,32000,1000,"Tiệm Gạo Hương Đồng","Đồng bằng sông Cửu Long","Đậy kín, để nơi khô ráo","Gạo hạt dài, cơm mềm và thơm nhẹ. Bán theo gói 1 kg.",new String[]{"Để nguyên"},new int[]{0})
    );

    static Product product(int id) {
        for (Product product : CATALOG) if (product.id == id) return product;
        throw new IllegalArgumentException("Unknown product " + id);
    }

    static List<String> shops() {
        List<String> result = new ArrayList<>();
        for (Product product : CATALOG) if (!result.contains(product.shop)) result.add(product.shop);
        return result;
    }

    static final class Line {
        static final int MAX_QUANTITY=99;
        final int productId, prep;
        int quantity;
        Line(int productId, int prep, int quantity) {
            Product item = MarketData.product(productId);
            if (prep < 0 || prep >= item.preparation.length || quantity < 1 || quantity > MAX_QUANTITY)
                throw new IllegalArgumentException("Invalid cart line");
            this.productId=productId; this.prep=prep; this.quantity=quantity;
        }
        Product product() { return MarketData.product(productId); }
        int grams() { return product().grams * quantity; }
        int itemPrice() { return product().price * quantity; }
        int prepFee() { return product().fee[prep] * quantity; }
        int price() { return itemPrice() + prepFee(); }
        int priceAt(int actual) {
            return (int) ((product().price * (long) actual + product().grams / 2) / product().grams) + prepFee();
        }
        int minWeight() { return product().department == 3 ? grams() : grams() * 90 / 100; }
        int maxWeight() { return product().department == 3 ? grams() : grams() * 110 / 100; }
        int sampleWeight() { return product().department == 3 ? grams() : grams() + grams() / 20; }
        boolean validWeight(int grams) { return grams >= minWeight() && grams <= maxWeight(); }
        String describe(int actual) {
            return (actual > 0 ? "Cân " + weight(actual) : weight(grams()))
                + (product().preparation.length > 1 ? " · " + product().preparation[prep] : "");
        }
    }

    static final class Address {
        final String name, street;
        final int tenths;
        Address(String name, String street, int tenths) { this.name=name; this.street=street; this.tenths=tenths; }
    }

    static final class Listing {
        final int id;
        String name, prep;
        int price, grams;
        boolean available;
        Listing(int id, String name, int price, int grams, String prep, boolean available) {
            this.id=id; this.name=name; this.price=price; this.grams=grams; this.prep=prep; this.available=available;
        }
    }

    enum StopState {
        PENDING("Chờ nhận đơn"), ACCEPTED("Đang soạn"), READY("Sẵn sàng lấy"), PICKED("Đã lấy");
        final String label;
        StopState(String label) { this.label=label; }
        boolean ready() { return this == READY || this == PICKED; }
    }

    enum Stage {
        PLACED("Đã nhận","Đã nhận đơn","Đơn của bạn đang được chuyển đến các sạp."),
        PREPARING("Soạn hàng","Các sạp đang soạn hàng","Từng sạp chuẩn bị món theo số lượng và cách sơ chế đã chọn."),
        COLLECTING("Gom món","Tài xế đang gom món","Tài xế ghé các điểm lấy để gom hàng vào một chuyến."),
        DELIVERING("Đang giao","Đang giao đến bạn","Các món đã được lấy và đang trên đường giao."),
        DELIVERED("Đã giao","Đã giao hàng","Các món trong đơn đã được bàn giao."),
        CANCELLED("Đã hủy","Đơn đã hủy","Tất cả các món trong đơn đều hết hàng.");
        final String label, title, detail;
        Stage(String label, String title, String detail) { this.label=label; this.title=title; this.detail=detail; }
    }

    enum ComplaintStatus {
        PENDING("Chờ duyệt"), APPROVED("Đã duyệt hoàn tiền mẫu"), REJECTED("Đã từ chối");
        final String label;
        ComplaintStatus(String label) { this.label=label; }
    }

    static final class FeePolicy {
        static final FeePolicy DEFAULT=new FeePolicy(15000,20,4000,3000,5000);
        final int base, includedTenths, perKm, perStop, parking;
        FeePolicy(int base,int includedTenths,int perKm,int perStop,int parking) {
            this.base=base; this.includedTenths=includedTenths; this.perKm=perKm; this.perStop=perStop; this.parking=parking;
        }
    }

    static final class Stop {
        final String shop;
        final List<Integer> lines;
        StopState state = StopState.PENDING;
        int rating;
        Stop(String shop, List<Integer> lines) { this.shop=shop; this.lines=lines; }
    }

    static final class Order {
        final int number, slot, stock, payment;
        final Address address;
        final FeePolicy fees;
        final List<Line> lines = new ArrayList<>();
        final List<Stop> stops = new ArrayList<>();
        final int[] weights;
        final boolean[] proofs;
        final String[] assignedShops;
        final boolean[] cancelledLines;
        boolean claimed, delivered, incidentPhoto, complaintPhoto;
        String incident="", reply="", complaint="";
        String dispatchDriver="";
        ComplaintStatus complaintStatus=ComplaintStatus.PENDING;
        int refundLine=-1, refundAmount;
        final Set<String> paidShops=new LinkedHashSet<>();
        int driverRating;

        Order(int number,List<Line> lines,Address address,int slot,int stock,int payment,FeePolicy fees) {
            this.number=number; this.address=address; this.slot=slot; this.stock=stock; this.payment=payment;
            this.fees=fees;
            for (Line line : lines) this.lines.add(new Line(line.productId,line.prep,line.quantity));
            int count=lines.size();
            weights=new int[count];
            proofs=new boolean[count];
            assignedShops=new String[count];
            cancelledLines=new boolean[count];
            for(int i=0;i<count;i++) assignedShops[i]=lines.get(i).product().shop;
            rebuildStops();
        }
        String code() { return "#DC"+number; }
        String window() { return "Ngày mai · " + SLOTS[slot]; }
        String otp() { return String.format(Locale.ROOT, "%04d", number * 37L % 10000); }
        int readyCount() { int n=0; for (Stop stop : stops) if (stop.state.ready()) n++; return n; }
        int pickedCount() { int n=0; for (Stop stop : stops) if (stop.state == StopState.PICKED) n++; return n; }
        boolean allReady() { return !stops.isEmpty() && readyCount() == stops.size(); }
        int nextPickup() {
            for (int i=0;i<stops.size();i++) if (stops.get(i).state != StopState.PICKED) return i;
            return -1;
        }
        Stage stage() {
            if (stops.isEmpty()) return Stage.CANCELLED;
            if (delivered) return Stage.DELIVERED;
            if (claimed) return nextPickup() == -1 ? Stage.DELIVERING : Stage.COLLECTING;
            for (Stop stop : stops) if (stop.state != StopState.PENDING) return Stage.PREPARING;
            return Stage.PLACED;
        }
        boolean canReady(int stop) {
            if (stops.get(stop).state != StopState.ACCEPTED) return false;
            for (int line : stops.get(stop).lines) {
                if (!lines.get(line).validWeight(weights[line])) return false;
            }
            return !exceedsHold();
        }
        void accept(int stop) { if (stops.get(stop).state == StopState.PENDING) stops.get(stop).state=StopState.ACCEPTED; }
        void weigh(int stop, int line, int grams) {
            if (stops.get(stop).state == StopState.ACCEPTED && stops.get(stop).lines.contains(line)) {
                weights[line]=grams;
            }
        }
        void sampleWeights(int stop) {
            for (int i : stops.get(stop).lines) weigh(stop,i,lines.get(i).sampleWeight());
        }
        void markReady(int stop) { if (canReady(stop)) stops.get(stop).state=StopState.READY; }
        void claim() { if (allReady()) claimed=true; }
        void pickup(int stop) {
            if (stage() == Stage.COLLECTING && nextPickup() == stop && stops.get(stop).state == StopState.READY)
                stops.get(stop).state=StopState.PICKED;
        }
        void handoff(String otp) { if (stage()==Stage.DELIVERING && otp().equals(otp)) delivered=true; }
        int actual(int line) {
            return lines.get(line).priceAt(weights[line]);
        }
        int total() {
            Quote quote=currentQuote();
            if (!allReady()) return quote.total();
            int price=quote.delivery;
            for (int i=0;i<lines.size();i++) if (!cancelledLines[i]) price+=actual(i);
            return price;
        }

        int hold() { return quote(lines,address,fees).hold(); }

        int parkingAllowance() {
            for(Stop stop:stops) if(stop.shop.startsWith("Sạp ")) return fees.parking;
            return 0;
        }

        Quote currentQuote() {
            List<Line> active=new ArrayList<>();
            for(int i=0;i<lines.size();i++) if(!cancelledLines[i]) active.add(lines.get(i));
            return quote(active,address,stops.size(),fees);
        }

        boolean changedShop(int line) { return !assignedShops[line].equals(lines.get(line).product().shop); }

        boolean canReportStock(int stop,int line) {
            Stop pickup=stops.get(stop);
            return !claimed && !pickup.state.ready() && pickup.lines.contains(line);
        }

        void reportStock(int stop,int line) {
            if(!canReportStock(stop,line)) return;
            weights[line]=0;
            proofs[line]=false;
            if(stock==1 || changedShop(line)) {
                cancelledLines[line]=true;
            } else {
                assignedShops[line]=backupShop(lines.get(line).product());
            }
            rebuildStops();
        }

        void rebuildStops() {
            Map<String,Stop> previous=new LinkedHashMap<>();
            for(Stop stop:stops) previous.put(stop.shop,stop);
            Map<String,List<Integer>> active=new LinkedHashMap<>();
            for(int i=0;i<lines.size();i++) {
                if(!cancelledLines[i]) active.computeIfAbsent(assignedShops[i],shop -> new ArrayList<>()).add(i);
            }
            stops.clear();
            for(Map.Entry<String,List<Integer>> entry:active.entrySet()) {
                Stop stop=new Stop(entry.getKey(),entry.getValue());
                Stop old=previous.get(stop.shop);
                if(old!=null) {
                    stop.state=old.state.ready() && !old.lines.equals(stop.lines) ? StopState.ACCEPTED : old.state;
                    stop.rating=old.rating;
                }
                stops.add(stop);
            }
        }

        boolean exceedsHold() {
            int total=currentQuote().delivery;
            for(Stop stop:stops) {
                for(int index:stop.lines) {
                    Line line=lines.get(index);
                    boolean useWeight=stop.state.ready() || line.validWeight(weights[index]);
                    total+=useWeight?actual(index):line.price();
                }
            }
            return total>hold();
        }
    }

    static final class Quote {
        final int goods, prep, distance, stops, delivery;
        Quote(int goods, int prep, int distance, int stops, int delivery) {
            this.goods=goods; this.prep=prep; this.distance=distance; this.stops=stops; this.delivery=delivery;
        }
        int total() { return goods+prep+delivery; }
        int hold() { return (int) ((total()*115L+99)/100); }
        String route() { return distance/10 + "," + distance%10 + " km · " + stops + " điểm lấy"; }
    }

    private static Map<String,List<Integer>> grouped(List<Line> lines) {
        Map<String,List<Integer>> groups = new LinkedHashMap<>();
        for (int i=0;i<lines.size();i++) groups.computeIfAbsent(lines.get(i).product().shop,key -> new ArrayList<>()).add(i);
        return groups;
    }

    static Quote quote(List<Line> lines,Address address,FeePolicy fees) {
        return quote(lines,address,grouped(lines).size(),fees);
    }

    private static Quote quote(List<Line> lines,Address address,int stops,FeePolicy fees) {
        int goods=0, prep=0;
        for (Line line : lines) { goods+=line.itemPrice(); prep+=line.prepFee(); }
        return new Quote(goods,prep,tripDistance(address,stops),stops,tripFee(address,stops,fees));
    }

    private static int tripDistance(Address address,int stops) {
        return stops==0 ? 0 : address.tenths+(stops-1)*5;
    }

    static int tripFee(Address address,int stops,FeePolicy fees) {
        int extra=Math.max(0,tripDistance(address,stops)-fees.includedTenths);
        return stops==0 ? 0 : fees.base+(int)((extra*(long)fees.perKm+5)/10)+(stops-1)*fees.perStop;
    }

    private static String backupShop(Product product) {
        if(product.department==1) return "Sạp Rau Cô Mai";
        if(product.department==3) return "Tiệm Gạo Chợ Mới";
        return product.id==3 ? "Sạp Gà Cô Hạnh" : "Sạp Cá Chú Sáu";
    }

    static Order seedOrder(Address address) {
        Order order=new Order(1000,Arrays.asList(new Line(1,0,1),new Line(4,2,1)),address,0,0,0,FeePolicy.DEFAULT);
        order.weights[0]=515;
        order.weights[1]=525;
        for (Stop stop : order.stops) stop.state=StopState.PICKED;
        order.claimed=true;
        order.delivered=true;
        return order;
    }

    static String money(int amount) { return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount)+"đ"; }
    static String weight(int grams) {
        if(grams<1000) return grams+" g";
        int remainder=grams%1000;
        return grams/1000+(remainder==0?"":","+String.format(Locale.ROOT,"%03d",remainder).replaceFirst("0+$",""))+" kg";
    }
    static String searchKey(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d');
    }
    static String digits(CharSequence value) { return value.toString().replaceAll("[^0-9]",""); }
    static int number(CharSequence value) {
        try { return Integer.parseInt(digits(value)); } catch (NumberFormatException error) { return 0; }
    }

    private MarketData() {}
}
