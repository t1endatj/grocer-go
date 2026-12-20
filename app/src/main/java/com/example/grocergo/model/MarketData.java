package com.example.grocergo.model;

import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.searchKey;
import static com.example.grocergo.util.Formatters.weight;

import com.example.grocergo.R;
import com.example.grocergo.service.Money;
import com.example.grocergo.service.SettlementService;
import com.example.grocergo.service.ShippingCalculator;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// chứa dữ liệu và quy tắc dùng chung cho món, đơn hàng và phí giao
public final class MarketData {
  public static final int PRODUCE = 1, MEAT = 2, DRY_GOODS = 3, SEASONING = 5;
  public static final String[] DEPARTMENTS = {
    "Tất cả", "Rau quả", "Thịt & Cá", "Đồ khô", "Khác", "Gia vị"
  };
  public static final String[] SLOTS = {"08:30 – 10:00", "10:30 – 12:00", "16:00 – 17:30"};
  public static final String[] PAYMENT = {"Ví đi chợ"};
  public static final String[] STOCK = {"Tìm sạp khác", "Bỏ món hết hàng"};

  public static String[] departments() {
    return DEPARTMENTS.clone();
  }

  public static String[] stockOptions() {
    return STOCK.clone();
  }

  public static boolean isDryDepartment(int department) {
    return department == DRY_GOODS || department == SEASONING;
  }

  public static final class Nutrition {
    public final int calories;
    public final double carbs, protein, fat;

    public Nutrition(int calories, double carbs, double protein, double fat) {
      this.calories = calories;
      this.carbs = carbs;
      this.protein = protein;
      this.fat = fat;
    }
  }

  public static final class ProductDetails {
    public final Nutrition nutrition;
    public final String shelfLife, season, shoppingTip, servingIdea;

    public ProductDetails(
        Nutrition nutrition,
        String shelfLife,
        String season,
        String shoppingTip,
        String servingIdea) {
      this.nutrition = nutrition;
      this.shelfLife = shelfLife;
      this.season = season;
      this.shoppingTip = shoppingTip;
      this.servingIdea = servingIdea;
    }
  }

  public static final class Product {
    public final int id, department, image, price, grams;
    public final String name, origin, storage, description, unit;
    public final String shop;
    public String brand = "", packSize = "", photo = "";
    public String infoSource = "", photoSource = "", photoCredit = "";
    public String fishFamily = "", fishMode = "", fishSize = "";
    public int fishGrams, sourceId;
    public final String[] preparation;
    public final int[] fee;
    public final ProductDetails details;

    public Product(
        int id,
        String name,
        int department,
        int image,
        int price,
        int grams,
        String shop,
        String origin,
        String storage,
        String description,
        String[] preparation,
        int[] fee) {
      this(
          id,
          name,
          department,
          image,
          price,
          grams,
          department == 3 ? "gói" : "g",
          shop,
          origin,
          storage,
          description,
          preparation,
          fee);
    }

    public Product(
        int id,
        String name,
        int department,
        int image,
        int price,
        int grams,
        String unit,
        String shop,
        String origin,
        String storage,
        String description,
        String[] preparation,
        int[] fee) {
      this(
          id,
          name,
          department,
          image,
          price,
          grams,
          unit,
          shop,
          origin,
          storage,
          description,
          preparation,
          fee,
          null);
    }

    public Product(
        int id,
        String name,
        int department,
        int image,
        int price,
        int grams,
        String unit,
        String shop,
        String origin,
        String storage,
        String description,
        String[] preparation,
        int[] fee,
        ProductDetails details) {
      this.id = id;
      this.name = name;
      this.department = department;
      this.image = image;
      this.price = price;
      this.grams = grams;
      this.unit = unit;
      this.shop = shop;
      this.origin = origin;
      this.storage = storage;
      this.description = description;
      this.preparation = preparation;
      this.fee = fee;
      this.details = details;
    }

    public boolean byWeight() {
      return unit.equals("g") || unit.equals("kg");
    }

    public boolean isAwaitingShop() {
      return shop.isEmpty();
    }

    public String priceUnit() {
      return byWeight() ? weight(grams) : unit;
    }

    public String amountLabel(int amount) {
      return byWeight() ? weight(amount) : amount + " " + unit;
    }

    public int amountLimit() {
      return byWeight() ? 20000 : 99;
    }

    public int estimatedTotal(int amount) {
      return priceFor(amount, price);
    }

    public Product atShop(String assignedShop, int assignedPrice) {
      Product copy =
          new Product(
              id,
              name,
              department,
              image,
              assignedPrice,
              grams,
              unit,
              assignedShop,
              origin,
              storage,
              description,
              preparation,
              fee,
              details);
      copy.brand = brand;
      copy.packSize = packSize;
      copy.photo = photo;
      copy.infoSource = infoSource;
      copy.photoSource = photoSource;
      copy.photoCredit = photoCredit;
      copy.fishFamily = fishFamily;
      copy.fishMode = fishMode;
      copy.fishSize = fishSize;
      copy.fishGrams = fishGrams;
      copy.sourceId = sourceId;
      return copy;
    }

    int priceFor(int amount, int unitPrice) {
      return byWeight()
          ? Money.weightPrice(unitPrice, amount, grams)
          : unitPrice * amount;
    }

    public String meatGroup() {
      if (!fishFamily.isEmpty()) return fishFamily;
      if (department != 2) return "";
      String key = " " + searchKey(name).replaceAll("[^a-z0-9]+", " ") + " ";
      if (key.contains(" ca bo ")) return "";
      if (key.contains(" ga ")) return "Thịt gà";
      if (key.contains(" vit ")) return "Thịt vịt";
      if (key.contains(" heo ") || key.contains(" lon ")) return "Thịt heo";
      if (key.contains(" bo ")) return "Thịt bò";
      return "";
    }
  }

  static final List<Product> CATALOG =
      Arrays.asList(
          new Product(
              1,
              "Dưa leo baby",
              1,
              R.drawable.market_cucumber,
              18000,
              500,
              "Sạp Rau Cô Lan",
              "Đà Lạt, Lâm Đồng",
              "Ngăn mát tủ lạnh",
              "Dưa leo trái nhỏ, vỏ mỏng và giòn. Hợp ăn tươi, làm salad hoặc ăn kèm món nướng.",
              new String[] {"Để nguyên"},
              new int[] {0}),
          new Product(
              2,
              "Cà chua bi",
              1,
              R.drawable.market_tomato,
              26000,
              500,
              "Sạp Rau Cô Lan",
              "Đơn Dương, Lâm Đồng",
              "Nơi thoáng mát",
              "Cà chua bi chín đỏ, vị chua ngọt nhẹ. Dùng cho salad, sốt mì hoặc nướng cùng rau"
                  + " củ.",
              new String[] {"Để nguyên"},
              new int[] {0}),
          new Product(
              3,
              "Đùi gà tươi",
              2,
              R.drawable.market_chicken,
              48000,
              500,
              "Sạp Gà Bà Năm",
              "Đồng Nai",
              "Bảo quản lạnh",
              "Đùi gà còn da, thích hợp để chiên giòn, kho gừng hoặc nướng.",
              new String[] {"Để nguyên", "Chặt miếng"},
              new int[] {0, 3000}),
          new Product(
              4,
              "Cá chẽm tươi",
              2,
              R.drawable.market_fish,
              69000,
              500,
              "Sạp Cá Anh Tư",
              "Bà Rịa",
              "Bảo quản lạnh",
              "Cá chẽm thịt trắng, thích hợp hấp gừng, kho hoặc nướng.",
              new String[] {"Để nguyên", "Đánh vảy", "Làm sạch"},
              new int[] {0, 3000, 5000}),
          new Product(
              5,
              "Bơ Hass",
              1,
              R.drawable.market_avocado,
              39000,
              500,
              "Sạp Rau Cô Lan",
              "Đắk Lắk",
              "Để ở nhiệt độ phòng đến khi chín",
              "Bơ Hass có thịt mịn và béo nhẹ. Dùng làm sinh tố, trộn salad hoặc phết bánh mì.",
              new String[] {"Để nguyên"},
              new int[] {0}),
          new Product(
              6,
              "Gạo thơm",
              3,
              R.drawable.market_rice,
              32000,
              1000,
              "Tiệm Gạo Hương Đồng",
              "Đồng bằng sông Cửu Long",
              "Đậy kín, để nơi khô ráo",
              "Gạo hạt dài, cơm mềm và thơm nhẹ. Bán theo gói 1 kg.",
              new String[] {"Để nguyên"},
              new int[] {0}));

  public static List<Product> catalog() {
    return Collections.unmodifiableList(CATALOG);
  }

  public static Product product(int id) {
    for (Product product : CATALOG) if (product.id == id) return product;
    throw new IllegalArgumentException("Unknown product " + id);
  }

  // lưu gram với món bán theo cân và số đơn vị với món đếm theo gói, con hoặc chai
  public static final class Line {
    public final int productId;
    private final Product product;
    public final int prep;
    public int unitPrice, quantity;
    public boolean selected = true;
    public String note;

    public Line(int productId, int prep, int count) {
      this(productId, prep, count, "", MarketData.product(productId).price);
    }

    public Line(int productId, int prep, int count, String note, int unitPrice) {
      this(
          MarketData.product(productId),
          prep,
          legacyAmount(MarketData.product(productId), count),
          note,
          unitPrice);
    }

    public Line(Product product, int prep, int amount, String note, int unitPrice) {
      if (prep < 0 || prep >= product.preparation.length || amount < 1)
        throw new IllegalArgumentException("Invalid order line");
      this.product = product;
      this.productId = product.id;
      this.prep = prep;
      this.quantity = amount;
      this.note = note;
      this.unitPrice = unitPrice;
    }

    private static int legacyAmount(Product product, int count) {
      return product.byWeight() ? product.grams * count : count;
    }

    Line copy() {
      Line copy = new Line(product, prep, quantity, note, unitPrice);
      copy.selected = selected;
      return copy;
    }

    public String preparationNote() {
      if (!note.trim().isEmpty()) return note.trim();
      return prep == 0 ? "" : product.preparation[prep];
    }

    public Product product() {
      return product;
    }

    public int quantity() {
      return quantity;
    }

    public String note() {
      return note;
    }

    public boolean isSelected() {
      return selected;
    }

    public int grams() {
      return product.byWeight() ? quantity : product.grams * quantity;
    }

    int itemPrice() {
      return product.priceFor(quantity, unitPrice);
    }

    int prepFee() {
      return product.fee[prep] * (product.byWeight() ? quantity / product.grams : quantity);
    }

    public int price() {
      return itemPrice() + prepFee();
    }

    public int priceAt(int actual) {
      return priceAt(actual, unitPrice);
    }

    public int priceAt(int actual, int price) {
      return product.priceFor(product.byWeight() ? actual : quantity, price) + prepFee();
    }

    public int minWeight() {
      return product.byWeight() ? (int) ((grams() * 9L + 9) / 10) : grams();
    }

    public int maxWeight() {
      return product.byWeight() ? (int) (grams() * 11L / 10) : grams();
    }

    int sampleWeight() {
      return product.byWeight() ? grams() + grams() / 20 : grams();
    }

    public boolean fixedWeight() {
      return !product.byWeight();
    }

    public boolean validWeight(int grams) {
      return fixedWeight()
          ? grams == grams()
          : com.example.grocergo.service.SubOrderService.isWithinWeightTolerance(grams(), grams);
    }

    public String describe(int actual) {
      return actual > 0 && product.byWeight()
          ? "Cân " + weight(actual)
          : product.amountLabel(quantity);
    }
  }

  public static final class Address {
    public final String name, street;
    public final int tenths;
    public final GeoPoint point;

    public Address(String name, String street, int tenths) {
      this(name, street, tenths, null);
    }

    public Address(String name, String street, int tenths, GeoPoint point) {
      this.name = name;
      this.street = street;
      this.tenths = tenths;
      this.point = point;
    }
  }

  public static final class GeoPoint {
    public final double lat, lon;

    public GeoPoint(double lat, double lon) {
      this.lat = lat;
      this.lon = lon;
    }

    public String label() {
      return String.format(Locale.ROOT, "%.5f, %.5f", lat, lon);
    }

    public double distanceTo(GeoPoint other) {
      return ShippingCalculator.haversineKm(lat, lon, other.lat, other.lon);
    }
  }

  public static final GeoPoint THAO_DIEN = new GeoPoint(10.803, 106.734);
  public static final GeoPoint AN_KHANH = new GeoPoint(10.789, 106.738);
  public static final GeoPoint BINH_AN = new GeoPoint(10.795, 106.728);

  public static final class Listing {
    public static final String[] DEPARTMENTS = {"Rau quả", "Thịt cá", "Đồ khô", "Khác", "Gia vị"};
    static final String[] UNITS = {"kg", "g", "mớ", "con", "gói", "chai"};
    public final int id;
    public String name, unit, shop;
    public int price, department, productId, areas;
    public boolean available;
    public String brand = "", packSize = "", photo = "";
    public String fishFamily = "", fishMode = "", fishSize = "";
    public int fishGrams, sourceId;
    public final Map<String, DailyStock> days = new LinkedHashMap<>();

    public static final class DailyStock {
      public final int price, quantity, lowStock, previousPrice;
      public final boolean available;
      public final long updatedAt;

      public DailyStock(
          int price,
          boolean available,
          int quantity,
          int lowStock,
          int previousPrice,
          long updatedAt) {
        this.price = price;
        this.available = available;
        this.quantity = quantity;
        this.lowStock = lowStock;
        this.previousPrice = previousPrice;
        this.updatedAt = updatedAt;
      }
    }

    public DailyStock offer(String day) {
      DailyStock found = days.get(day);
      if (found != null) return found;
      return new DailyStock(
          price, days.isEmpty() && available, -1, unit.equals("kg") ? 1000 : 1, price, 0);
    }

    public int todayPrice() {
      return offer(com.example.grocergo.data.SaleDay.date(0)).price;
    }

    public boolean sellingToday() {
      DailyStock d = offer(com.example.grocergo.data.SaleDay.date(0));
      return d.available && d.quantity != 0;
    }

    public Listing(
        int id,
        int productId,
        String shop,
        int areas,
        String name,
        int price,
        int department,
        String unit,
        boolean available) {
      this.id = id;
      this.productId = productId;
      this.shop = shop;
      this.areas = areas;
      this.name = name;
      this.price = price;
      this.department = department;
      this.unit = unit;
      this.available = available;
    }

    public static String[] departments() {
      return DEPARTMENTS.clone();
    }

    public static String[] units() {
      return UNITS.clone();
    }

    public String name() {
      return name;
    }

    public String unit() {
      return unit;
    }

    public int price() {
      return price;
    }

    public int department() {
      return department;
    }

    public boolean isAvailable() {
      return available;
    }
  }

  public enum StopState {
    PENDING("Chờ nhận đơn"),
    ACCEPTED("Đang soạn"),
    READY("Sẵn sàng lấy"),
    PICKED("Đã lấy"),
    CANCELLED("Đã hủy");
    public final String label;

    StopState(String label) {
      this.label = label;
    }

    public boolean ready() {
      return this == READY || this == PICKED;
    }

    public boolean isCancelled() {
      return this == CANCELLED;
    }
  }

  public enum Stage {
    PLACED("Đã đặt", "Đã đặt", "Bạn có thể hủy khi đơn chưa bắt đầu phân sạp."),
    DISPATCHING("Đang phân đơn", "Đang phân đơn", "Đơn đang được chuyển đến các sạp."),
    PREPARING(
        "Đang chuẩn bị",
        "Các sạp đang soạn hàng",
        "Từng sạp chuẩn bị món theo số lượng và ghi chú bạn gửi."),
    COLLECTING(
        "Gom món", "Tài xế đang gom món", "Tài xế ghé các điểm lấy để gom hàng vào một chuyến."),
    DELIVERING("Đang giao", "Đang giao đến bạn", "Các món đã được lấy và đang trên đường giao."),
    DELIVERED("Hoàn tất", "Đã giao hàng", "Các món trong đơn đã được bàn giao."),
    CANCELLED("Đã hủy", "Đơn đã hủy", "Tất cả các món trong đơn đều hết hàng.");
    public final String label, title, detail;

    Stage(String label, String title, String detail) {
      this.label = label;
      this.title = title;
      this.detail = detail;
    }

    public String title() {
      return title;
    }

    public String detail() {
      return detail;
    }
  }

  public enum ComplaintStatus {
    PENDING("Chờ duyệt"),
    APPROVED("Đã duyệt hoàn tiền mẫu"),
    REJECTED("Đã từ chối");
    public final String label;

    ComplaintStatus(String label) {
      this.label = label;
    }
  }

  public static final class FeePolicy {
    public static final FeePolicy DEFAULT = new FeePolicy(15000, 20, 4000, 3000);
    public final int base, includedTenths, perKm, perStop, commissionPercent;

    public FeePolicy(int base, int includedTenths, int perKm, int perStop) {
      this(base, includedTenths, perKm, perStop, 5);
    }

    public FeePolicy(int base, int includedTenths, int perKm, int perStop, int commissionPercent) {
      this.base = base;
      this.includedTenths = includedTenths;
      this.perKm = perKm;
      this.perStop = perStop;
      this.commissionPercent = commissionPercent;
    }
  }

  public static final class Stop {
    public final String shop;
    public final List<Integer> lines;
    public StopState state = StopState.PENDING;
    public int rating;
    public String review = "";

    Stop(String shop, List<Integer> lines) {
      this.shop = shop;
      this.lines = lines;
    }

    public List<Integer> lineIndexes() {
      return Collections.unmodifiableList(lines);
    }

    public StopState state() {
      return state;
    }

    public boolean isReady() {
      return state.ready();
    }

    public boolean isCancelled() {
      return state.isCancelled();
    }

    public String statusLabel() {
      return state.label;
    }

    public int rating() {
      return rating;
    }

    public String review() {
      return review;
    }
  }

  public static final class Order {
    public final int number, slot, stock, payment;
    public final Address address;
    public final FeePolicy fees;
    public final List<Line> lines = new ArrayList<>();
    public final List<Stop> stops = new ArrayList<>();
    public final int[] weights, actualPrices, replacementPrices;
    public final OrderPhotos photos;
    public final String[] assignedShops;
    public final boolean[] cancelledLines;
    public final long[] lineCancelledAt;
    public boolean claimed, delivered;
    public String complaint = "", scheduledWindow = "", customerPhone = "";
    public String complainantPhone = "";
    public long dispatchAt, deliveryDeadline, deliveredAt;
    public long placedAt, cancelledAt, refundAt;
    // Recorded transitions; zero means a legacy event time is unknown.
    public long dispatchedAt, preparingAt, readyAt, deliveringAt;
    public boolean customerCancelled, adminCancelled, dispatchStarted, walletCharged;
    public String dispatchDriver = "", dispatchDriverId = "";
    public boolean lockedPrices;
    public final Map<String, GeoPoint> shopPoints = new LinkedHashMap<>();
    public ComplaintStatus complaintStatus = ComplaintStatus.PENDING;
    public int complaintLine = -1, refundLine = -1, refundAmount;
    public boolean refundSettled;
    public final Set<String> paidShops = new LinkedHashSet<>();
    public int driverRating;
    public String driverReview = "";

    public Order(
        int number,
        List<Line> lines,
        Address address,
        int slot,
        int stock,
        int payment,
        FeePolicy fees) {
      this.number = number;
      this.address = address;
      this.slot = slot;
      this.stock = stock;
      this.payment = payment;
      this.fees = fees;
      for (Line line : lines) this.lines.add(line.copy());
      int count = lines.size();
      weights = new int[count];
      actualPrices = new int[count];
      replacementPrices = new int[count];
      photos = new OrderPhotos(count);
      assignedShops = new String[count];
      cancelledLines = new boolean[count];
      lineCancelledAt = new long[count];
      for (int i = 0; i < count; i++) assignedShops[i] = lines.get(i).product().shop;
      rebuildStops();
    }

    public int number() {
      return number;
    }

    public Address address() {
      return address;
    }

    public List<Stop> stops() {
      return Collections.unmodifiableList(stops);
    }

    public int lineCount() {
      return lines.size();
    }

    public Line line(int index) {
      return lines.get(index);
    }

    public boolean isCancelledLine(int index) {
      return cancelledLines[index];
    }

    public int weighedGrams(int index) {
      return weights[index];
    }

    public int enteredPrice(int index) {
      return actualPrices[index];
    }

    public int expectedPrice(int index, int grams) {
      Line line = lines.get(index);
      int price = replacementPrices[index] > 0 ? replacementPrices[index] : line.unitPrice;
      return line.priceAt(grams, price);
    }

    public boolean matchesPrice(int index, int amount) {
      return amount > 0 && (!lockedPrices || amount == expectedPrice(index, weights[index]));
    }

    public String assignedShop(int index) {
      return assignedShops[index];
    }

    public OrderPhotos photos() {
      return photos;
    }

    public boolean hasScalePhoto(int index) {
      return photos.hasScalePhoto(index);
    }

    public String scalePhoto(int index) {
      return photos.primaryScalePhoto(index);
    }

    public List<String> scalePhotos(int index) {
      return photos.scalePhotos(index);
    }

    public boolean isClaimed() {
      return claimed;
    }

    public boolean isDelivered() {
      return delivered;
    }

    public boolean hasDeliveryPhoto() {
      return photos.hasHandoverPhoto();
    }

    public String deliveryPhoto() {
      return photos.primaryHandoverPhoto();
    }

    public List<String> handoverPhotos() {
      return photos.handoverPhotos();
    }

    public String driverName() {
      return dispatchDriver;
    }

    public String stockOption() {
      return STOCK[stock];
    }

    public String paymentLabel() {
      return payment == 0 ? PAYMENT[0] : "Phương thức cũ (chưa tích hợp thanh toán)";
    }

    public String complaint() {
      return complaint;
    }

    public String complaintStatusLabel() {
      return complaintStatus.label;
    }

    public boolean hasComplaintPhoto() {
      return photos.hasComplaintPhoto();
    }

    public String complaintPhoto() {
      List<String> list = photos.complaintPhotos();
      return list.isEmpty() ? "" : list.get(0);
    }

    public List<String> complaintPhotos() {
      return photos.complaintPhotos();
    }

    public int refundAmount() {
      return refundAmount;
    }

    public int commission(int goods) {
      return Money.commission(goods, fees.commissionPercent);
    }

    public int shopRefund(String shop) {
      return refundLine >= 0
              && refundLine < assignedShops.length
              && shop.equals(assignedShops[refundLine])
          ? refundAmount
          : 0;
    }

    public int driverRating() {
      return driverRating;
    }

    public String driverReview() {
      return driverReview;
    }

    public String code() {
      return "#DC" + number;
    }

    public String window() {
      return scheduledWindow.isEmpty() ? "Chưa lưu khung giờ giao" : scheduledWindow;
    }

    public boolean cancelledByCustomer() {
      return customerCancelled;
    }

    public boolean cancelledByAdmin() {
      return adminCancelled;
    }

    public List<Stop> activeStops() {
      List<Stop> result = new ArrayList<>();
      for (Stop stop : stops) if (!stop.isCancelled()) result.add(stop);
      return Collections.unmodifiableList(result);
    }

    public int activeStopCount() {
      int n = 0;
      for (Stop stop : stops) if (!stop.isCancelled()) n++;
      return n;
    }

    public int pickedCount() {
      int n = 0;
      for (Stop stop : stops) if (stop.state == StopState.PICKED) n++;
      return n;
    }

    public boolean allReady() {
      List<Stop> active = activeStops();
      return !active.isEmpty() && active.stream().allMatch(Stop::isReady);
    }

    public boolean isReviewed() {
      if (driverRating > 0) return true;
      for (Stop stop : stops) if (stop.rating > 0) return true;
      return false;
    }

    public int nextPickup() {
      for (int i = 0; i < stops.size(); i++) {
        Stop stop = stops.get(i);
        if (!stop.isCancelled() && stop.state != StopState.PICKED) return i;
      }
      return -1;
    }

    public Stage stage() {
      List<Stop> active = activeStops();
      if (active.isEmpty()) return Stage.CANCELLED;
      if (delivered) return Stage.DELIVERED;
      if (claimed) return nextPickup() == -1 ? Stage.DELIVERING : Stage.COLLECTING;
      for (Stop stop : active) if (stop.state != StopState.PENDING) return Stage.PREPARING;
      return dispatchStarted ? Stage.DISPATCHING : Stage.PLACED;
    }

    // chỉ cho chốt đơn con khi đủ cân, giá và ảnh bắt buộc, trong hạn mức tạm giữ
    public boolean canReady(int stop) {
      if (stops.get(stop).state != StopState.ACCEPTED) return false;
      for (int line : stops.get(stop).lines) {
        Line item = lines.get(line);
        if (!item.validWeight(weights[line])
            || !matchesPrice(line, actualPrices[line])
            || (!item.fixedWeight() && photos.scalePhotos(line).isEmpty())) return false;
      }
      return !exceedsHold();
    }

    public void accept(int stop) {
      if (stops.get(stop).state == StopState.PENDING) stops.get(stop).state = StopState.ACCEPTED;
    }

    public boolean cancel() {
      if (stage() != Stage.PLACED) return false;
      customerCancelled = true;
      cancelLines();
      return true;
    }

    public boolean isOverdue(long now) {
      return deliveryDeadline > 0
          && now > deliveryDeadline
          && !delivered
          && stage() != Stage.CANCELLED;
    }

    public boolean cancelOverdue(long now) {
      if (!isOverdue(now)) return false;
      adminCancelled = true;
      claimed = false;
      cancelLines();
      return true;
    }

    private void cancelLines() {
      Arrays.fill(cancelledLines, true);
      rebuildStops();
    }

    public void dispatch() {
      dispatchStarted = true;
      for (int i = 0; i < assignedShops.length; i++)
        if (assignedShops[i].isEmpty()) cancelledLines[i] = true;
      rebuildStops();
    }

    public void weigh(int stop, int line, int grams) {
      if (canEditMeasurement(stop, line)) weights[line] = grams;
    }

    public void setActualPrice(int stop, int line, int amount) {
      if (!canEditMeasurement(stop, line)) return;
      actualPrices[line] = Math.max(0, amount);
      if (lines.get(line).fixedWeight()) weights[line] = lines.get(line).grams();
    }

    private boolean canEditMeasurement(int stop, int line) {
      Stop target = stops.get(stop);
      return target.state == StopState.ACCEPTED && target.lines.contains(line);
    }

    public void fillSampleMeasurements(int stop) {
      Stop target = stops.get(stop);
      if (target.state != StopState.ACCEPTED) return;
      for (int i : target.lines) {
        Line line = lines.get(i);
        weights[i] = line.sampleWeight();
        if (actualPrices[i] == 0 || lockedPrices) actualPrices[i] = expectedPrice(i, weights[i]);
      }
    }

    public boolean markReady(int stop) {
      if (!canReady(stop)) return false;
      stops.get(stop).state = StopState.READY;
      return true;
    }

    public void pickup(int stop) {
      if (claimed
          && !delivered
          && stop >= 0
          && nextPickup() == stop
          && stops.get(stop).state == StopState.READY) stops.get(stop).state = StopState.PICKED;
    }

    public boolean finishDelivery(long now) {
      if (stage() != Stage.DELIVERING || !photos.hasHandoverPhoto()) return false;
      delivered = true;
      deliveredAt = now;
      return true;
    }

    public int actual(int line) {
      return actualPrices[line] > 0 ? actualPrices[line] : expectedPrice(line, weights[line]);
    }

    public int total() {
      Quote quote = currentQuote();
      if (!allReady()) return quote.total();
      int price = quote.delivery;
      for (int i = 0; i < lines.size(); i++) if (!cancelledLines[i]) price += actual(i);
      return price;
    }

    private Quote originalQuote() {
      return quote(lines, address, fees, shopPoints);
    }

    public int hold() {
      return originalQuote().hold();
    }

    /** Phần tiền tạm giữ ước tính (ceil 115%) của riêng một dòng hàng; món chưa ghép sạp = 0. */
    public int lineHold(int index) {
      if (index < 0 || index >= lines.size()) return 0;
      Line line = lines.get(index);
      return line.product().isAwaitingShop() ? 0 : Money.holdGoods(line.price());
    }

    /** Tổng tiền tạm giữ của các dòng đã bị hủy sau khi đặt (NEW-08), chặn trần theo phần giữ hàng gốc. */
    public int cancelledLinesHold() {
      Quote original = originalQuote();
      int maxGoodsHold = Money.holdGoods(original.goods + original.prep);
      int sum = 0;
      for (int i = 0; i < lines.size(); i++) {
        if (cancelledLines[i]) sum += lineHold(i);
      }
      return Math.min(sum, maxGoodsHold);
    }

    /** Phần chênh lệch phí giao được giải phóng ngay khi số điểm lấy giảm sau khi hủy món (NEW-08). */
    public int cancelledDeliveryRelease() {
      if (stage() == Stage.CANCELLED) return 0;
      Quote original = originalQuote();
      Quote current = currentQuote();
      return Math.max(0, original.delivery - current.delivery);
    }

    /** Thời điểm hủy dòng gần nhất (dùng ghi mốc thời gian sổ ví). */
    public long latestLineCancelledAt() {
      long latest = 0;
      for (long t : lineCancelledAt) if (t > latest) latest = t;
      return latest;
    }

    /** Phần tạm giữ còn đang bị khóa sau khi đã giải phóng các dòng hủy và chênh lệch ship. */
    public int activeHold() {
      if (stage() == Stage.CANCELLED) return 0;
      return Math.max(0, hold() - cancelledLinesHold() - cancelledDeliveryRelease());
    }

    public Quote currentQuote() {
      List<Line> active = new ArrayList<>();
      int priceAdjustment = 0;
      for (int i = 0; i < lines.size(); i++) {
        if (cancelledLines[i]) continue;
        Line line = lines.get(i);
        active.add(line);
        if (replacementPrices[i] > 0)
          priceAdjustment += expectedPrice(i, line.grams()) - line.price();
      }
      List<String> shops = new ArrayList<>();
      for (Stop stop : stops) if (!stop.isCancelled()) shops.add(stop.shop);
      Quote calculated = quote(active, address, shops, fees, shopPoints);
      if (!lockedPrices) return calculated;
      Quote original = originalQuote();
      int adjusted =
          ShippingCalculator.feeAtDistance(
              Math.min(calculated.distance, original.distance), calculated.stops, fees);
      int capped = Math.min(adjusted, original.delivery);
      return new Quote(
          calculated.goods + priceAdjustment,
          calculated.prep,
          calculated.distance,
          calculated.stops,
          capped,
          fees);
    }

    public boolean changedShop(int line) {
      return !assignedShops[line].equals(lines.get(line).product().shop);
    }

    public boolean canReportStock(int stop, int line) {
      if (stop < 0 || stop >= stops.size()) return false;
      Stop pickup = stops.get(stop);
      return !claimed && !pickup.isCancelled() && !pickup.state.ready() && pickup.lines.contains(line);
    }

    public List<String> reportStock(int stop, int line) {
      return reportStock(stop, line, backupShop(lines.get(line).product()), 0, null);
    }

    public List<String> reportStock(int stop, int line, String alternative) {
      return reportStock(stop, line, alternative, 0, null);
    }

    // xóa dữ liệu cân và ảnh cân của dòng hết hàng rồi chuyển sạp một lần hoặc bỏ món
    public List<String> reportStock(
        int stop, int line, String alternative, int price, GeoPoint point) {
      if (!canReportStock(stop, line)) return Collections.emptyList();
      weights[line] = 0;
      actualPrices[line] = 0;
      List<String> clearedPhotos = photos.clearScalePhotos(line);
      if (stock == 1 || changedShop(line) || alternative.isEmpty()) {
        cancelledLines[line] = true;
        if (lineCancelledAt[line] == 0) lineCancelledAt[line] = System.currentTimeMillis();
      } else {
        assignedShops[line] = alternative;
        replacementPrices[line] = price;
        if (point != null) shopPoints.put(alternative, point);
      }
      rebuildStops();
      return clearedPhotos;
    }

    // giữ bản ghi đơn con ở trạng thái CANCELLED khi toàn bộ món của sạp đó bị hủy (TC-12)
    public void rebuildStops() {
      Map<String, Stop> previous = new LinkedHashMap<>();
      for (Stop stop : stops) previous.put(stop.shop, stop);
      Map<String, List<Integer>> active = new LinkedHashMap<>();
      Map<String, List<Integer>> cancelled = new LinkedHashMap<>();
      for (int i = 0; i < lines.size(); i++) {
        if (assignedShops[i].isEmpty()) continue;
        if (!cancelledLines[i])
          active.computeIfAbsent(assignedShops[i], shop -> new ArrayList<>()).add(i);
        else cancelled.computeIfAbsent(assignedShops[i], shop -> new ArrayList<>()).add(i);
      }
      stops.clear();
      for (String shop : orderedShops(address, new ArrayList<>(active.keySet()), shopPoints)) {
        Stop stop = new Stop(shop, active.get(shop));
        Stop old = previous.get(stop.shop);
        if (old != null && !old.isCancelled()) {
          stop.state =
              old.state.ready() && !old.lines.equals(stop.lines) ? StopState.ACCEPTED : old.state;
          stop.rating = old.rating;
          stop.review = old.review;
        }
        stops.add(stop);
      }
      for (Map.Entry<String, List<Integer>> entry : cancelled.entrySet()) {
        if (active.containsKey(entry.getKey())) continue;
        Stop stop = new Stop(entry.getKey(), entry.getValue());
        stop.state = StopState.CANCELLED;
        stops.add(stop);
      }
    }

    public boolean exceedsHold() {
      long total = currentQuote().delivery;
      for (Stop stop : stops) {
        if (stop.isCancelled()) continue;
        for (int index : stop.lines) {
          Line line = lines.get(index);
          boolean hasActual =
              actualPrices[index] > 0 || stop.state.ready() || line.validWeight(weights[index]);
          total += hasActual ? actual(index) : expectedPrice(index, line.grams());
        }
      }
      return total > activeHold();
    }
  }

  public static final class Quote {
    public final int goods, delivery;
    final int prep, distance, stops;
    private final FeePolicy policy;

    Quote(int goods, int prep, int distance, int stops, int delivery, FeePolicy policy) {
      this.goods = goods;
      this.prep = prep;
      this.distance = distance;
      this.stops = stops;
      this.delivery = delivery;
      this.policy = policy;
    }

    public int total() {
      return goods + prep + delivery;
    }

    public int hold() {
      return SettlementService.calculateHoldAmount(goods + prep, delivery);
    }

    // Rough travel time at 20 km/h plus five minutes per pickup.
    public int estimatedMinutes() {
      return Math.max(5, distance * 3 / 10 + stops * 5);
    }

    public String route() {
      return distance / 10 + "," + distance % 10 + " km · " + stops + " điểm lấy";
    }

    public String feesDescription() {
      return money(policy.base)
          + " cơ bản cho "
          + policy.includedTenths / 10.0
          + " km · "
          + money(policy.perKm)
          + "/km vượt · "
          + money(policy.perStop)
          + "/điểm lấy thêm";
    }
  }

  static Quote quote(List<Line> lines, Address address, FeePolicy fees) {
    return quote(lines, address, fees, Collections.emptyMap());
  }

  static Quote quote(
      List<Line> lines, Address address, FeePolicy fees, Map<String, GeoPoint> points) {
    Set<String> shops = new LinkedHashSet<>();
    for (Line line : lines) if (!line.product().shop.isEmpty()) shops.add(line.product().shop);
    return quote(
        lines, address, orderedShops(address, new ArrayList<>(shops), points), fees, points);
  }

  private static Quote quote(
      List<Line> lines,
      Address address,
      List<String> shops,
      FeePolicy fees,
      Map<String, GeoPoint> points) {
    int goods = 0, prep = 0;
    for (Line line : lines) {
      if (line.product().isAwaitingShop()) continue;
      goods += line.itemPrice();
      prep += line.prepFee();
    }
    int stops = shops.size(), distance = tripDistance(address, shops, points);
    return new Quote(
        goods,
        prep,
        distance,
        stops,
        ShippingCalculator.feeAtDistance(distance, stops, fees),
        fees);
  }

  // tính quãng đường qua từng điểm lấy và đến nhà khách, có hệ số đường bộ
  private static int tripDistance(
      Address address, List<String> shops, Map<String, GeoPoint> points) {
    if (shops.isEmpty()) return 0;
    if (address.point == null) return ShippingCalculator.tripDistance(address, shops.size());
    GeoPoint from = null;
    double km = 0;
    for (String shop : shops) {
      GeoPoint to = shopPoint(shop, points);
      if (from != null) km += from.distanceTo(to);
      from = to;
    }
    return ShippingCalculator.roadDistanceTenths(km + from.distanceTo(address.point));
  }

  // bắt đầu từ điểm gần khách và lần lượt chọn sạp gần điểm vừa ghé
  private static List<String> orderedShops(
      Address address, List<String> shops, Map<String, GeoPoint> points) {
    if (address.point == null || shops.size() < 2) return shops;
    List<String> remaining = new ArrayList<>(shops), sorted = new ArrayList<>();
    GeoPoint from = address.point;
    while (!remaining.isEmpty()) {
      String nearest = remaining.get(0);
      for (String shop : remaining) {
        if (from.distanceTo(shopPoint(shop, points)) < from.distanceTo(shopPoint(nearest, points)))
          nearest = shop;
      }
      sorted.add(nearest);
      remaining.remove(nearest);
      from = shopPoint(nearest, points);
    }
    return sorted;
  }

  private static GeoPoint shopPoint(String shop, Map<String, GeoPoint> points) {
    GeoPoint saved = points.get(shop);
    return saved == null ? sampleShopPoint(shop) : saved;
  }

  public static GeoPoint sampleShopPoint(String shop) {
    switch (shop) {
      case "Sạp Rau Cô Lan":
        return new GeoPoint(10.808, 106.730);
      case "Sạp Cá Anh Tư":
        return new GeoPoint(10.798, 106.729);
      case "Sạp Gà Bà Năm":
        return new GeoPoint(10.805, 106.732);
      case "Sạp Rau Cô Mai":
        return new GeoPoint(10.808, 106.736);
      case "Sạp Gà Cô Hạnh":
        return new GeoPoint(10.794, 106.733);
      case "Sạp Cá Chú Sáu":
        return new GeoPoint(10.786, 106.735);
      case "Tiệm Gạo Hương Đồng":
        return new GeoPoint(10.784, 106.743);
      case "Tiệm Gạo Chợ Mới":
        return new GeoPoint(10.792, 106.740);
      case "Bách Hóa Xanh Thảo Điền":
        return new GeoPoint(10.803, 106.734);
      default:
        return THAO_DIEN;
    }
  }

  private static String backupShop(Product product) {
    if (product.department == 1) return "Sạp Rau Cô Mai";
    if (isDryDepartment(product.department)) return "Tiệm Gạo Chợ Mới";
    return product.id == 4 ? "Sạp Cá Chú Sáu" : "Sạp Gà Cô Hạnh";
  }

  public static Order seedOrder(Address address) {
    Order order =
        new Order(
            1000,
            Arrays.asList(new Line(1, 0, 1), new Line(4, 2, 1)),
            address,
            0,
            0,
            0,
            FeePolicy.DEFAULT);
    order.weights[0] = 515;
    order.weights[1] = 525;
    for (Stop stop : order.stops) stop.state = StopState.PICKED;
    order.claimed = true;
    order.delivered = true;
    return order;
  }

  private MarketData() {}
}
