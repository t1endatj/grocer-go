package com.example.grocergo;

import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class MarketData {
    static final String[] DEPARTMENTS = {"Tất cả", "Rau quả", "Thịt cá", "Đồ khô"};
    static final String[] SLOTS = {"08:30 – 09:30", "10:30 – 11:45", "16:00 – 17:30"};
    static final String[] PAYMENT = {"Ví đi chợ", "Thẻ Visa •••• 2486"};
    static final String[] STOCK = {"Tìm sạp khác", "Bỏ món hết hàng"};

    public static String[] departments() { return DEPARTMENTS.clone(); }
    public static String[] deliverySlots() { return SLOTS.clone(); }
    public static String[] stockOptions() { return STOCK.clone(); }
    public static String[] paymentOptions() { return PAYMENT.clone(); }

    public static final class Product {
        public final int id, department, image, price, grams;
        public final String name, origin, storage, description;
        final String shop;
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

    public static List<Product> catalog() { return Collections.unmodifiableList(CATALOG); }

    public static Product product(int id) {
        for (Product product : CATALOG) if (product.id == id) return product;
        throw new IllegalArgumentException("Unknown product " + id);
    }

    public static final class Line {
        static final int MAX_QUANTITY=99;
        public final int productId;
        final int prep, unitPrice;
        int quantity;
        String note;
        Line(int productId, int prep, int quantity) {
            this(productId,prep,quantity,"");
        }
        Line(int productId, int prep, int quantity, String note) {
            this(productId,prep,quantity,note,MarketData.product(productId).price);
        }
        Line(int productId,int prep,int quantity,String note,int unitPrice) {
            Product item = MarketData.product(productId);
            if (prep < 0 || prep >= item.preparation.length || quantity < 1 || quantity > MAX_QUANTITY)
                throw new IllegalArgumentException("Invalid cart line");
            this.productId=productId; this.prep=prep; this.quantity=quantity; this.note=note;
            this.unitPrice=unitPrice;
        }
        public String preparationNote() {
            if(!note.trim().isEmpty()) return note.trim();
            return prep==0?"":product().preparation[prep];
        }
        public Product product() { return MarketData.product(productId); }
        public int quantity() { return quantity; }
        public String note() { return note; }
        public int grams() { return product().grams * quantity; }
        int itemPrice() { return unitPrice * quantity; }
        int prepFee() { return product().fee[prep] * quantity; }
        public int price() { return itemPrice() + prepFee(); }
        public int priceAt(int actual) {
            return (int) ((unitPrice * (long) actual + product().grams / 2) / product().grams) + prepFee();
        }
        public int minWeight() { return product().department == 3 ? grams() : grams() * 90 / 100; }
        public int maxWeight() { return product().department == 3 ? grams() : grams() * 110 / 100; }
        int sampleWeight() { return product().department == 3 ? grams() : grams() + grams() / 20; }
        public boolean fixedWeight() { return minWeight()==maxWeight(); }
        public boolean validWeight(int grams) { return grams >= minWeight() && grams <= maxWeight(); }
        public String describe(int actual) {
            return actual > 0 ? "Cân " + weight(actual) : weight(grams());
        }
    }

    public static final class Address {
        public final String name, street;
        final int tenths;
        Address(String name, String street, int tenths) { this.name=name; this.street=street; this.tenths=tenths; }
    }

    public static final class Listing {
        static final String[] DEPARTMENTS={"Rau quả","Thịt cá","Đồ khô","Khác"};
        static final String[] UNITS={"kg","g","mớ","con","gói"};
        public final int id;
        String name, unit;
        int price, department;
        boolean available;
        Listing(int id,String name,int price,int department,String unit,boolean available) {
            this.id=id; this.name=name; this.price=price; this.department=department;
            this.unit=unit; this.available=available;
        }
        public static String[] departments() { return DEPARTMENTS.clone(); }
        public static String[] units() { return UNITS.clone(); }
        public String name() { return name; }
        public String unit() { return unit; }
        public int price() { return price; }
        public int department() { return department; }
        public boolean isAvailable() { return available; }
    }

    public enum StopState {
        PENDING("Chờ nhận đơn"), ACCEPTED("Đang soạn"), READY("Sẵn sàng lấy"), PICKED("Đã lấy");
        final String label;
        StopState(String label) { this.label=label; }
        boolean ready() { return this == READY || this == PICKED; }
    }

    public enum Stage {
        PLACED("Đã nhận","Đã nhận đơn","Đơn của bạn đang được chuyển đến các sạp."),
        PREPARING("Soạn hàng","Các sạp đang soạn hàng","Từng sạp chuẩn bị món theo số lượng và ghi chú bạn gửi."),
        COLLECTING("Gom món","Tài xế đang gom món","Tài xế ghé các điểm lấy để gom hàng vào một chuyến."),
        DELIVERING("Đang giao","Đang giao đến bạn","Các món đã được lấy và đang trên đường giao."),
        DELIVERED("Đã giao","Đã giao hàng","Các món trong đơn đã được bàn giao."),
        CANCELLED("Đã hủy","Đơn đã hủy","Tất cả các món trong đơn đều hết hàng.");
        final String label, title, detail;
        Stage(String label, String title, String detail) { this.label=label; this.title=title; this.detail=detail; }
        public String title() { return title; }
        public String detail() { return detail; }
    }

    enum ComplaintStatus {
        PENDING("Chờ duyệt"), APPROVED("Đã duyệt hoàn tiền mẫu"), REJECTED("Đã từ chối");
        final String label;
        ComplaintStatus(String label) { this.label=label; }
    }

    static final class FeePolicy {
        static final FeePolicy DEFAULT=new FeePolicy(15000,20,4000,3000);
        final int base, includedTenths, perKm, perStop;
        FeePolicy(int base,int includedTenths,int perKm,int perStop) {
            this.base=base; this.includedTenths=includedTenths; this.perKm=perKm; this.perStop=perStop;
        }
    }

    public static final class Stop {
        public final String shop;
        final List<Integer> lines;
        StopState state = StopState.PENDING;
        int rating;
        String review="";
        Stop(String shop, List<Integer> lines) { this.shop=shop; this.lines=lines; }
        public List<Integer> lineIndexes() { return Collections.unmodifiableList(lines); }
        public StopState state() { return state; }
        public boolean isReady() { return state.ready(); }
        public String statusLabel() { return state.label; }
        public int rating() { return rating; }
        public String review() { return review; }
    }

    public static final class Order {
        final int number, slot, stock, payment;
        final Address address;
        final FeePolicy fees;
        final List<Line> lines = new ArrayList<>();
        final List<Stop> stops = new ArrayList<>();
        final int[] weights, actualPrices;
        final boolean[] proofs;
        final String[] scalePhotos;
        final String[] assignedShops;
        final boolean[] cancelledLines;
        boolean claimed, delivered, complaintPhoto;
        String complaint="", deliveryPhoto="";
        String dispatchDriver="";
        ComplaintStatus complaintStatus=ComplaintStatus.PENDING;
        int refundLine=-1, refundAmount;
        final Set<String> paidShops=new LinkedHashSet<>();
        int driverRating;
        String driverReview="";

        Order(int number,List<Line> lines,Address address,int slot,int stock,int payment,FeePolicy fees) {
            this.number=number; this.address=address; this.slot=slot; this.stock=stock; this.payment=payment;
            this.fees=fees;
            for (Line line : lines) this.lines.add(new Line(line.productId,line.prep,line.quantity,line.note.trim(),line.unitPrice));
            int count=lines.size();
            weights=new int[count];
            actualPrices=new int[count];
            proofs=new boolean[count];
            scalePhotos=new String[count];
            Arrays.fill(scalePhotos,"");
            assignedShops=new String[count];
            cancelledLines=new boolean[count];
            for(int i=0;i<count;i++) assignedShops[i]=lines.get(i).product().shop;
            rebuildStops();
        }
        public int number() { return number; }
        public Address address() { return address; }
        public List<Stop> stops() { return Collections.unmodifiableList(stops); }
        public int lineCount() { return lines.size(); }
        public Line line(int index) { return lines.get(index); }
        public boolean isCancelledLine(int index) { return cancelledLines[index]; }
        public int weighedGrams(int index) { return weights[index]; }
        public int enteredPrice(int index) { return actualPrices[index]; }
        public String assignedShop(int index) { return assignedShops[index]; }
        public boolean hasScalePhoto(int index) { return proofs[index]; }
        public String scalePhoto(int index) { return scalePhotos[index]; }
        public boolean isClaimed() { return claimed; }
        public boolean isDelivered() { return delivered; }
        public boolean hasDeliveryPhoto() { return !deliveryPhoto.isEmpty(); }
        public String deliveryPhoto() { return deliveryPhoto; }
        public String driverName() { return dispatchDriver; }
        public String stockOption() { return STOCK[stock]; }
        public String paymentLabel() { return PAYMENT[payment]; }
        public String complaint() { return complaint; }
        public String complaintStatusLabel() { return complaintStatus.label; }
        public boolean hasComplaintPhoto() { return complaintPhoto; }
        public int refundAmount() { return refundAmount; }
        public int driverRating() { return driverRating; }
        public String driverReview() { return driverReview; }

        public String code() { return "#DC"+number; }
        public String window() { return "Ngày mai · " + SLOTS[slot]; }
        public int pickedCount() { int n=0; for (Stop stop : stops) if (stop.state == StopState.PICKED) n++; return n; }
        public boolean allReady() { return !stops.isEmpty() && stops.stream().allMatch(Stop::isReady); }
        public boolean isReviewed() {
            if(driverRating>0) return true;
            for(Stop stop:stops) if(stop.rating>0) return true;
            return false;
        }
        public int nextPickup() {
            for (int i=0;i<stops.size();i++) if (stops.get(i).state != StopState.PICKED) return i;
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
                if (!lines.get(line).validWeight(weights[line]) || actualPrices[line]<=0) return false;
            }
            return !exceedsHold();
        }
        void accept(int stop) { if (stops.get(stop).state == StopState.PENDING) stops.get(stop).state=StopState.ACCEPTED; }
        void weigh(int stop, int line, int grams) {
            if(canEditMeasurement(stop,line)) weights[line]=grams;
        }
        void setActualPrice(int stop,int line,int amount) {
            if(canEditMeasurement(stop,line)) actualPrices[line]=Math.max(0,amount);
        }
        private boolean canEditMeasurement(int stop,int line) {
            Stop target=stops.get(stop);
            return target.state==StopState.ACCEPTED && target.lines.contains(line);
        }
        void fillSampleMeasurements(int stop) {
            Stop target=stops.get(stop);
            if(target.state!=StopState.ACCEPTED) return;
            for(int i:target.lines) {
                Line line=lines.get(i);
                weights[i]=line.sampleWeight();
                if(actualPrices[i]==0) actualPrices[i]=line.priceAt(weights[i]);
            }
        }

        boolean markReady(int stop) {
            if(!canReady(stop)) return false;
            stops.get(stop).state=StopState.READY;
            return true;
        }

        void pickup(int stop) {
            if(claimed && !delivered && stop>=0 && nextPickup()==stop && stops.get(stop).state==StopState.READY)
                stops.get(stop).state=StopState.PICKED;
        }
        void finishDelivery() { if(stage()==Stage.DELIVERING && !deliveryPhoto.isEmpty()) delivered=true; }
        public int actual(int line) {
            return actualPrices[line]>0?actualPrices[line]:lines.get(line).priceAt(weights[line]);
        }
        public int total() {
            Quote quote=currentQuote();
            if (!allReady()) return quote.total();
            int price=quote.delivery;
            for (int i=0;i<lines.size();i++) if (!cancelledLines[i]) price+=actual(i);
            return price;
        }

        public int hold() { return quote(lines,address,fees).hold(); }

        public Quote currentQuote() {
            List<Line> active=new ArrayList<>();
            for(int i=0;i<lines.size();i++) if(!cancelledLines[i]) active.add(lines.get(i));
            return quote(active,address,stops.size(),fees);
        }

        public boolean changedShop(int line) { return !assignedShops[line].equals(lines.get(line).product().shop); }

        public boolean canReportStock(int stop,int line) {
            Stop pickup=stops.get(stop);
            return !claimed && !pickup.state.ready() && pickup.lines.contains(line);
        }

        void reportStock(int stop,int line) {
            if(!canReportStock(stop,line)) return;
            weights[line]=0;
            actualPrices[line]=0;
            proofs[line]=false;
            scalePhotos[line]="";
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
                    stop.review=old.review;
                }
                stops.add(stop);
            }
        }

        public boolean exceedsHold() {
            long total=currentQuote().delivery;
            for(Stop stop:stops) {
                for(int index:stop.lines) {
                    Line line=lines.get(index);
                    boolean hasActual=actualPrices[index]>0 || stop.state.ready() || line.validWeight(weights[index]);
                    total+=hasActual?actual(index):line.price();
                }
            }
            return total>hold();
        }
    }

    public static final class Quote {
        public final int goods, delivery;
        final int prep, distance, stops;
        Quote(int goods, int prep, int distance, int stops, int delivery) {
            this.goods=goods; this.prep=prep; this.distance=distance; this.stops=stops; this.delivery=delivery;
        }
        public int total() { return goods+prep+delivery; }
        public int hold() { return (int) ((total()*115L+99)/100); }
        public String route() { return distance/10 + "," + distance%10 + " km · " + stops + " điểm lấy"; }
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

    public static String money(int amount) { return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount)+"đ"; }
    public static String weight(int grams) {
        if(grams<1000) return grams+" g";
        int remainder=grams%1000;
        return grams/1000+(remainder==0?"":","+String.format(Locale.ROOT,"%03d",remainder).replaceFirst("0+$",""))+" kg";
    }
    public static String searchKey(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d');
    }
    public static String digits(CharSequence value) { return value.toString().replaceAll("[^0-9]",""); }
    public static int number(CharSequence value) {
        try { return Integer.parseInt(digits(value)); } catch (NumberFormatException error) { return 0; }
    }

    private MarketData() {}
}
