package com.example.grocergo.data;

import static com.example.grocergo.data.DemoOrderJson.*;
import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.util.Formatters.searchKey;
import static com.example.grocergo.util.Formatters.weight;

import android.content.SharedPreferences;
import android.util.Log;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// quản lý giỏ hàng, địa chỉ, danh mục và ví mẫu trên thiết bị
public final class DemoStore {
  static final long DISPATCH_DELAY_MS = 15_000L;
  private final SharedPreferences preferences;
  final AdminStore admin;
  private final DemoAccounts accounts;
  private final DemoOrders orders;
  private final DemoWallet wallet;
  private final List<Line> cart = new ArrayList<>();
  private final List<Line> cartView = Collections.unmodifiableList(cart);
  private final List<Address> addresses = new ArrayList<>();
  private final List<Listing> listings = new ArrayList<>();
  private String[] sellerProfile = {"Sạp Rau Cô Lan", "Chợ Thảo Điền"};
  private String[] driverProfile = {"Nguyễn Minh An", "59-AB 248.60", "Xe máy"};
  int address, stock;
  private long deliveryDay;
  private boolean driverOnline = true;

  public boolean driverOnline() {
    return driverOnline;
  }

  public void setDriverOnline(boolean online) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("setDriverOnline", online);
      return;
    }
    driverOnline = online;
    save();
  }

  private String deliveryWindow = "";

  public DemoStore(SharedPreferences preferences) {
    this.preferences = preferences;
    admin = new AdminStore(preferences);
    accounts = new DemoAccounts(admin, this::save);
    orders = new DemoOrders(accounts, this::save);
    wallet = new DemoWallet(accounts, orders, this::save);
    defaults();
    restore();
    ReferenceCatalog.upgradeDefaults(listings);
    if (orders.startSampleComplaintWindow(System.currentTimeMillis())) save();
  }

  private void defaults() {
    addresses.clear();
    listings.clear();
    cart.clear();
    wallet.reset();
    accounts.reset();
    address = stock = 0;
    deliveryDay = 0;
    deliveryWindow = "";
    addresses.add(new Address("Nhà", "18 Đường số 12, Thảo Điền, TP.HCM", 24, THAO_DIEN));
    addresses.add(new Address("Văn phòng", "42 Quốc Hương, An Khánh, TP.HCM", 32, AN_KHANH));
    orders.reset(addresses.get(0));
    listings.addAll(DemoOffers.seed());
  }

  public Address address() {
    return addresses.get(address);
  }

  public List<Address> deliveryAddresses() {
    return Collections.unmodifiableList(addresses);
  }

  public List<Line> cartLines() {
    return cartView;
  }

  public DemoOrders orders() {
    return orders;
  }

  public DemoWallet wallet() {
    return wallet;
  }

  public AdminStore admin() {
    return admin;
  }

  // Called inside the server transaction, never from client-provided alert data.
  public void refreshOperationalAlerts(Map<String, String> imageHashes) {
    OperationalAlerts.refresh(
        admin, listings, orders.history(), imageHashes, System.currentTimeMillis());
  }

  // chỉ lấy các sản phẩm do gian hàng đang đăng nhập quản lý
  public List<Listing> sellerListings() {
    List<Listing> owned = new ArrayList<>();
    for (Listing listing : listings) if (listing.shop.equals(sellerId())) owned.add(listing);
    return owned;
  }

  private String sellerId() {
    AdminStore.Partner partner = accounts.partner();
    return partner != null && !partner.driver ? partner.id : "S01";
  }

  // lấy các dòng đã chọn để xác nhận đơn và tính tiền tạm giữ
  public List<Line> selectedCartLines() {
    List<Line> selected = new ArrayList<>();
    for (Line line : cart) if (line.selected) selected.add(line);
    return selected;
  }

  public void selectCartLine(Line line, boolean selected) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("selectCartLine", cart.indexOf(line), selected);
      return;
    }
    if (!cart.contains(line) || line.selected == selected) return;
    line.selected = selected;
    save();
  }

  public void selectAllCartLines(boolean selected) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("selectAllCartLines", selected);
      return;
    }
    for (Line line : cart) line.selected = selected && estimatedPrice(line.productId) > 0;
    save();
  }

  public Order checkoutPreview() {
    return planOrder(selectedCartLines());
  }

  public int selectedAddress() {
    return address;
  }

  public int selectedStockOption() {
    return stock;
  }

  public long deliveryDay(long now) {
    long today = DeliveryWindows.day(now, 0);
    return deliveryDay >= today && deliveryDay <= DeliveryWindows.day(now, 2) ? deliveryDay : today;
  }

  public String deliveryWindow() {
    return deliveryWindow;
  }

  public List<DeliveryWindows.Slot> deliverySlots() {
    boolean fresh =
        cart.stream()
            .anyMatch(line -> line.selected && !isDryDepartment(line.product().department));
    return DeliveryWindows.slots(fresh, deliveryAreas(address(), fresh));
  }

  public boolean hasValidDelivery(long now) {
    return selectedSlot(now) != null;
  }

  private DeliveryWindows.Slot selectedSlot(long now) {
    if (deliveryDay != deliveryDay(now)) return null;
    for (DeliveryWindows.Slot slot : deliverySlots()) {
      if (slot.label.equals(deliveryWindow) && slot.available(deliveryDay, now)) return slot;
    }
    return null;
  }

  public void chooseDelivery(long day, String window) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("chooseDelivery", day, window);
      return;
    }
    deliveryDay = day;
    deliveryWindow = window;
    save();
  }

  public void selectAddress(int index) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("selectAddress", index);
      return;
    }
    address = index;
    refreshCartPrices();
    save();
  }

  public void selectStockOption(int index) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("selectStockOption", index);
      return;
    }
    stock = index;
    save();
  }

  public void saveDeliveryAddress(int index, String name, String street, GeoPoint point) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveDeliveryAddress", index, name, street, point.lat, point.lon);
      return;
    }
    Address entry = new Address(name, street, 28, point);
    if (index < 0) {
      addresses.add(entry);
      address = addresses.size() - 1;
    } else addresses.set(index, entry);
    refreshCartPrices();
    save();
  }

  public DemoAccounts accounts() {
    return accounts;
  }

  public Listing listing(int id) {
    String seller = sellerId();
    for (Listing listing : listings)
      if (listing.id == id && listing.shop.equals(seller)) return listing;
    return null;
  }

  // gom các gian hàng đủ điều kiện theo mã sản phẩm để tính giá trung bình
  public List<Product> marketCatalog() {
    Map<Integer, List<Listing>> offers = new LinkedHashMap<>();
    for (Listing listing : listings) {
      if (eligible(listing, address()))
        offers.computeIfAbsent(listing.productId, id -> new ArrayList<>()).add(listing);
    }
    List<Product> products = new ArrayList<>();
    for (List<Listing> matches : offers.values()) products.add(quoteProduct(matches));
    return products;
  }

  public static final class ShopStock {
    public final String name, photo, source, credit;
    public final int image;
    public final boolean reference;
    public final List<Product> products;

    private ShopStock(String id, List<Product> products, String[] profile) {
      name = products.get(0).shop;
      String own = profile != null && profile.length > 8 ? profile[8] : "";
      if (own.isEmpty() && profile != null && profile.length > 7) own = profile[7];
      ReferenceShops.Entry fallback = ReferenceShops.find(id);
      reference = own.isEmpty() && fallback != null;
      photo = reference ? ReferenceCatalog.IMAGE_BASE + fallback.asset : own;
      image = reference ? fallback.image : com.example.grocergo.R.drawable.ic_shop;
      source = reference ? fallback.source : "";
      credit = reference ? fallback.credit : "";
      this.products = Collections.unmodifiableList(products);
    }
  }

  // giữ danh mục từng sạp dựa trên tồn kho và địa chỉ đang chọn
  public List<ShopStock> marketStockByShop() {
    Map<String, List<Product>> productsByShop = new LinkedHashMap<>();
    Address delivery = address();
    for (Listing listing : listings) {
      if (!eligible(listing, delivery)) continue;
      Product product = DemoOffers.snapshot(listing, shopName(listing), listing.todayPrice());
      productsByShop.computeIfAbsent(listing.shop, id -> new ArrayList<>()).add(product);
    }
    List<ShopStock> shops = new ArrayList<>();
    for (Map.Entry<String, List<Product>> entry : productsByShop.entrySet()) {
      AdminStore.Partner partner = admin.partner(entry.getKey());
      String[] profile = partner == null ? null : partner.profile;
      if (entry.getKey().equals("S01") && profile == null) profile = sellerProfile;
      shops.add(new ShopStock(entry.getKey(), entry.getValue(), profile));
    }
    return shops;
  }

  // giữ thông tin mô tả món khi vùng giao hiện tại không còn gian hàng bán
  public Product marketProduct(int id) {
    Listing fallback = null;
    List<Listing> offers = new ArrayList<>();
    for (Listing listing : listings) {
      if (listing.productId != id) continue;
      if (eligible(listing, address())) offers.add(listing);
      if (fallback == null) fallback = listing;
    }
    if (!offers.isEmpty()) return quoteProduct(offers);
    return fallback == null ? null : DemoOffers.snapshot(fallback, shopName(fallback), 0);
  }

  private Product quoteProduct(List<Listing> offers) {
    Listing first = offers.get(0);
    long total = 0;
    for (Listing listing : offers) total += listing.todayPrice();
    int average = (int) ((total + offers.size() / 2) / offers.size());
    return DemoOffers.snapshot(first, shopName(first), average);
  }

  private String shopName(Listing listing) {
    AdminStore.Partner partner = admin.partner(listing.shop);
    return partner == null ? "" : partner.name;
  }

  private boolean eligible(Listing listing, Address delivery) {
    AdminStore.Partner partner = admin.partner(listing.shop);
    if (!listing.sellingToday()
        || listing.todayPrice() <= 0
        || partner == null
        || partner.driver
        || partner.status != AdminStore.PartnerStatus.APPROVED) return false;
    boolean fresh = !isDryDepartment(listing.department + 1);
    if (!fresh) {
      for (AdminStore.Area area : admin.areas) if (area.active) return true;
      return false;
    }
    GeoPoint point = deliveryPoint(delivery);
    for (AdminStore.Area area : deliveryAreas(delivery, true)) {
      if (point.distanceTo(DemoOffers.shopPoint(partner)) <= area.freshRadius
          && area.center.distanceTo(DemoOffers.shopPoint(partner)) <= area.freshRadius) return true;
    }
    return false;
  }

  public boolean hasDeliveryCoverage() {
    Address delivery = address();
    for (Listing listing : listings) {
      if (eligible(listing, delivery)) return true;
    }
    return false;
  }

  // Coverage is geometric for fresh goods; dry goods are not restricted by area.dryRadius (F1).
  private List<AdminStore.Area> deliveryAreas(Address delivery, boolean fresh) {
    List<AdminStore.Area> result = new ArrayList<>();
    GeoPoint point = deliveryPoint(delivery);
    for (AdminStore.Area area : admin.areas) {
      if (!area.active) continue;
      if (!fresh
          || (area.center != null && point.distanceTo(area.center) <= area.freshRadius))
        result.add(area);
    }
    return result;
  }

  private AdminStore.Area deliveryArea(Address delivery, boolean fresh) {
    GeoPoint point = deliveryPoint(delivery);
    AdminStore.Area closest = null;
    double nearest = Double.POSITIVE_INFINITY;
    for (AdminStore.Area area : deliveryAreas(delivery, fresh)) {
      double distance = point.distanceTo(area.center);
      if (distance < nearest) {
        closest = area;
        nearest = distance;
      }
    }
    return closest;
  }

  private GeoPoint deliveryPoint(Address delivery) {
    if (delivery.point != null) return delivery.point;
    return DemoOffers.area(delivery) == DemoOffers.THAO_DIEN ? THAO_DIEN : AN_KHANH;
  }

  private double distance(Listing listing, Address delivery) {
    return deliveryPoint(delivery).distanceTo(DemoOffers.shopPoint(admin.partner(listing.shop)));
  }

  // phân sạp dự kiến trước khi tính phí giao và khóa giá cho đơn
  private Order planOrder(List<Line> selected) {
    Address delivery = address();
    List<Listing> assignments = new ArrayList<>();
    Map<String, Integer> shops = new LinkedHashMap<>();
    for (Line line : selected) {
      Listing offer = chooseOffer(line, delivery, shops.keySet(), null, "");
      assignments.add(offer);
      if (offer != null) shops.merge(shopName(offer), 1, Integer::sum);
    }
    if (shops.size() > 3) {
      List<String> ranked = new ArrayList<>(shops.keySet());
      ranked.sort((a, b) -> Integer.compare(shops.get(b), shops.get(a)));
      Set<String> retained = new LinkedHashSet<>(ranked.subList(0, 3));
      for (int i = 0; i < assignments.size(); i++) {
        Listing offer = assignments.get(i);
        if (offer != null && !retained.contains(shopName(offer)))
          assignments.set(i, chooseOffer(selected.get(i), delivery, retained, retained, ""));
      }
    }
    List<Line> lines = new ArrayList<>();
    Map<String, GeoPoint> points = new LinkedHashMap<>();
    for (int i = 0; i < selected.size(); i++) {
      Line line = selected.get(i);
      Listing offer = assignments.get(i);
      String shop = offer == null ? "" : shopName(offer);
      Product item =
          offer == null
              ? line.product().atShop("", line.unitPrice)
              : DemoOffers.snapshot(offer, shop, offer.todayPrice());
      lines.add(new Line(item, 0, line.quantity, line.note, item.price));
      if (offer != null) points.put(shop, DemoOffers.shopPoint(admin.partner(offer.shop)));
    }
    Order order = new Order(orders.latestNumber() + 1, lines, delivery, 0, stock, 0, admin.fees);
    order.lockedPrices = true;
    order.shopPoints.putAll(points);
    order.rebuildStops();
    return order;
  }

  private Listing chooseOffer(
      Line line, Address delivery, Set<String> preferred, Set<String> allowed, String excluded) {
    return chooseOffer(line, delivery, preferred, allowed, excluded, 0);
  }

  private Listing chooseOffer(
      Line line,
      Address delivery,
      Set<String> preferred,
      Set<String> allowed,
      String excluded,
      int maxLineTotal) {
    boolean dry = isDryDepartment(line.product().department);
    List<Listing> candidates = new ArrayList<>();
    for (Listing listing : listings) {
      if (listing.productId != line.productId || !eligible(listing, delivery)) continue;
      String shop = shopName(listing);
      if (shop.equals(excluded) || (allowed != null && !allowed.contains(shop))) continue;
      // Phân đơn ban đầu áp trần 120%; chuyển sạp khi hết hàng áp trần 115% theo mức tạm giữ (F4)
      int maxPercent = excluded.isEmpty() ? 120 : 115;
      if (listing.todayPrice() * 100L > line.unitPrice * (long) maxPercent) continue;
      // Khi chuyển sạp, thành tiền mới không được vượt phần tạm giữ của dòng (NEW-02)
      if (maxLineTotal > 0 && line.priceAt(line.grams(), listing.todayPrice()) > maxLineTotal)
        continue;
      candidates.add(listing);
    }
    if (candidates.isEmpty()) return null;
    if (!dry) {
      double highest = 0;
      for (Listing listing : candidates)
        highest = Math.max(highest, orders.sellerRating(shopName(listing)));
      double minimum = Math.min(4, highest);
      candidates.removeIf(listing -> orders.sellerRating(shopName(listing)) < minimum);
    }
    if (!preferred.isEmpty()
        && candidates.stream().anyMatch(listing -> preferred.contains(shopName(listing)))
        && (!dry || !excluded.isEmpty()))
      candidates.removeIf(listing -> !preferred.contains(shopName(listing)));
    candidates.sort(
        (a, b) -> {
          double da = distance(a, delivery), db = distance(b, delivery);
          if (Math.abs(da - db) >= 1e-6) return Double.compare(da, db);
          int rc =
              Integer.compare(
                  orders.sellerReviewCount(shopName(b)), orders.sellerReviewCount(shopName(a)));
          if (rc != 0) return rc;
          return Integer.compare(a.id, b.id);
        });
    Listing nearest = candidates.get(0);
    if (dry) return nearest;
    double nearestDistance = distance(nearest, delivery);
    for (Listing listing : candidates) {
      double dist = distance(listing, delivery);
      if (dist - nearestDistance >= 0.5) break;
      double rating = orders.sellerRating(shopName(listing));
      double bestRating = orders.sellerRating(shopName(nearest));
      if (Double.compare(rating, bestRating) != 0) {
        if (rating > bestRating) nearest = listing;
        continue;
      }
      // Cùng mức sao: gần hơn thắng; nếu vẫn hòa khoảng cách thì nhiều lượt đánh giá hơn, rồi id (NEW-05)
      double bestDist = distance(nearest, delivery);
      if (Math.abs(dist - bestDist) >= 1e-6) {
        if (dist < bestDist) nearest = listing;
        continue;
      }
      int reviews = orders.sellerReviewCount(shopName(listing));
      int bestReviews = orders.sellerReviewCount(shopName(nearest));
      if (reviews != bestReviews) {
        if (reviews > bestReviews) nearest = listing;
      } else if (listing.id < nearest.id) {
        nearest = listing;
      }
    }
    return nearest;
  }

  public List<String> reportOutOfStock(Order order, int stop, int line) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("reportOutOfStock", order.number(), stop, line);
      return Collections.emptyList();
    }
    if (order == null
        || stop < 0
        || stop >= order.stops().size()
        || !orders.canActForShop(order.stops().get(stop).shop)
        || !order.canReportStock(stop, line)) return Collections.emptyList();
    Set<String> remaining = new LinkedHashSet<>();
    for (Stop entry : order.stops())
      if (!entry.isCancelled() && (entry.lines.size() > 1 || !entry.lines.contains(line)))
        remaining.add(entry.shop);
    int lineHoldLimit = order.lineHold(line);
    Listing replacement =
        chooseOffer(
            order.line(line),
            order.address(),
            remaining,
            remaining.size() >= 3 ? remaining : null,
            order.assignedShop(line),
            lineHoldLimit);
    if (replacement != null
        && lineHoldLimit > 0
        && order.line(line).priceAt(order.line(line).grams(), replacement.todayPrice())
            > lineHoldLimit) {
      replacement = null;
    }
    List<String> clearedPhotos =
        order.reportStock(
            stop,
            line,
            replacement == null ? "" : shopName(replacement),
            replacement == null ? 0 : replacement.todayPrice(),
            replacement == null ? null : DemoOffers.shopPoint(admin.partner(replacement.shop)));
    if (order.stage() == Stage.CANCELLED) order.cancelledAt = System.currentTimeMillis();
    else if (order.allReady() && order.readyAt == 0) order.readyAt = System.currentTimeMillis();
    save();
    return clearedPhotos;
  }

  public int estimatedPrice(int productId) {
    Product item = marketProduct(productId);
    return item == null ? 0 : item.price;
  }

  public boolean canCheckout() {
    boolean selected = false;
    for (Line line : cart) {
      if (!line.selected) continue;
      if (estimatedPrice(line.productId) <= 0) return false;
      selected = true;
    }
    return selected;
  }

  public int walletBalance() {
    return wallet.balance();
  }

  public Line cartLine(Line original, int amount) {
    Product offered = marketProduct(original.productId);
    boolean deliverable = offered != null && offered.price > 0;
    Line line =
        new Line(
            deliverable ? offered : original.product(),
            0,
            amount,
            original.preparationNote(),
            deliverable ? offered.price : original.unitPrice);
    line.selected = original.selected;
    return line;
  }

  public void refreshCartPrices() {
    for (int i = 0; i < cart.size(); i++) cart.set(i, cartLine(cart.get(i), cart.get(i).quantity));
  }

  public boolean saveListing(Listing listing, String name, int price, int department, String unit) {
    if (RemoteActions.enabled()) {
      RemoteActions.send(
          "saveListing", listing == null ? -1 : listing.id, name, price, department, unit);
      return true;
    }
    String owner = sellerId();
    if (listing != null && !listing.shop.equals(owner)) return false;
    String key = searchKey(name);
    int productId = 0, nextId = nextListingId();
    for (Listing entry : listings) {
      if (entry.department == department
          && entry.unit.equals(unit)
          && searchKey(entry.name).equals(key)) {
        if (entry != listing && entry.shop.equals(owner)) return false;
        productId = entry.productId;
      }
    }
    if (productId == 0) {
      boolean sameBasis =
          listing != null && listing.unit.equals(unit) && listing.department == department;
      boolean shared =
          sameBasis
              && listings.stream()
                  .anyMatch(other -> other != listing && other.productId == listing.productId);
      productId = sameBasis && !shared ? listing.productId : nextId;
    }
    if (listing == null)
      listings.add(
          new Listing(
              nextId, productId, owner, DemoOffers.BOTH, name, price, department, unit, true));
    else {
      listing.productId = productId;
      listing.name = name;
      listing.price = price;
      listing.department = department;
      listing.unit = unit;
    }
    refreshCartPrices();
    save();
    return true;
  }

  public void setListingAvailability(Listing listing, boolean available) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("setListingAvailability", listing.id, available);
      return;
    }
    if (!listing.shop.equals(sellerId())) return;
    Listing.DailyStock current = listing.offer(SaleDay.date(0));
    saveDailyListing(
        listing, SaleDay.date(0), current.price, available, current.quantity, current.lowStock);
    refreshCartPrices();
    save();
  }

  public boolean saveDailyListing(
      Listing listing, String day, int price, boolean available, int quantity, int lowStock) {
    if (listing == null
        || !listing.shop.equals(sellerId())
        || !day.equals(SaleDay.date(0)) && !day.equals(SaleDay.date(1))
        || price <= 0
        || price > 10000000
        || quantity < -1
        || quantity > 1000000
        || lowStock < 0
        || lowStock > 1000000) return false;
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveDailyListing", listing.id, day, price, available, quantity, lowStock);
      return true;
    }
    String today = SaleDay.date(0);
    if (listing.days.isEmpty()) listing.days.put(today, listing.offer(today));
    Listing.DailyStock previous = listing.offer(day);
    listing.days.put(
        day,
        new Listing.DailyStock(
            price, available, quantity, lowStock, previous.price, System.currentTimeMillis()));
    listing.days.keySet().removeIf(key -> key.compareTo(SaleDay.date(-7)) < 0);
    refreshCartPrices();
    save();
    return true;
  }

  public boolean saveListingFull(
      int id,
      String name,
      int price,
      int department,
      String unit,
      String brand,
      String pack,
      String day,
      int quantity,
      int low) {
    if (RemoteActions.enabled()) {
      RemoteActions.send(
          "saveListingFull", id, name, price, department, unit, brand, pack, day, quantity, low);
      return true;
    }
    Listing item = id < 0 ? null : listing(id);
    if (id >= 0 && item == null) return false;
    int next = nextListingId();
    String today = SaleDay.date(0);
    Listing.DailyStock todayBefore = item == null ? null : item.offer(today);
    if (!saveListing(item, name, price, department, unit)) return false;
    if (item == null) item = listing(next);
    if (!day.equals(today))
      item.days.put(
          today,
          todayBefore == null
              ? new Listing.DailyStock(price, false, 0, low, price, 0)
              : todayBefore);
    return saveListingDetails(item, brand, pack)
        && saveDailyListing(item, day, price, true, quantity, low);
  }

  public boolean saveListingDetails(Listing listing, String brand, String packSize) {
    if (listing == null
        || !listing.shop.equals(sellerId())
        || brand.length() > 80
        || packSize.length() > 80) return false;
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveListingDetails", listing.id, brand, packSize);
      return true;
    }
    listing.brand = brand.trim();
    listing.packSize = packSize.trim();
    save();
    return true;
  }

  public int sellerCount(int productId) {
    int count = 0;
    for (Listing l : listings) if (l.productId == productId && eligible(l, address())) count++;
    return count;
  }

  public long productUpdatedAt(int productId) {
    long time = 0;
    for (Listing l : listings)
      if (l.productId == productId && eligible(l, address()))
        time = Math.max(time, l.offer(SaleDay.date(0)).updatedAt);
    return time;
  }

  public boolean configureFish(int id, String day, JSONObject config) {
    Listing base = listing(id);
    if (base == null || base.department != 1 || !base.name.startsWith("Cá ")) return false;
    if (!day.equals(SaleDay.date(0)) && !day.equals(SaleDay.date(1))) return false;
    if (RemoteActions.enabled()) {
      RemoteActions.send("configureFish", id, day, config);
      return true;
    }
    boolean kg = config.optBoolean("kg"), large = config.optBoolean("large");
    JSONArray sizes = config.optJSONArray("sizes"), parts = config.optJSONArray("parts");
    if (sizes == null || parts == null || sizes.length() > 3 || parts.length() > 4) return false;
    boolean hasWhole = false, hasPortion = false;
    for (int i = 0; i < sizes.length(); i++) hasWhole |= sizes.optInt(i) > 0;
    for (int i = 0; i < parts.length(); i++) hasPortion |= parts.optInt(i) > 0;
    if (!kg && !hasWhole && (!large || !hasPortion)) return false;
    for (int i = 0; i < sizes.length(); i++) {
      int grams = sizes.optInt(i);
      if (grams != 0 && (grams < 100 || grams > 5000)) return false;
    }
    for (int i = 0; i < parts.length(); i++) {
      int price = parts.optInt(i);
      if (price < 0 || price > 10000000) return false;
    }
    String family = base.fishFamily.isEmpty() ? base.name : base.fishFamily;
    int source = base.sourceId > 0 ? base.sourceId : base.productId;
    base.fishFamily = family;
    base.fishMode = "kg";
    base.sourceId = source;
    java.util.Set<Integer> enabled = new java.util.HashSet<>();
    enabled.add(base.id);
    Listing.DailyStock offer = base.offer(day);
    saveDailyListing(base, day, offer.price, kg, offer.quantity, offer.lowStock);
    String[] names = {"Nhỏ", "Vừa", "Lớn"};
    for (int i = 0; i < sizes.length(); i++) {
      int grams = sizes.optInt(i);
      if (grams == 0) continue;
      String name = family + " · Nguyên con " + names[i] + " (~" + grams + " g)";
      Listing variant =
          fishVariant(base, name, family, "whole", names[i], grams, source, offer.price, day);
      enabled.add(variant.id);
    }
    String[] cuts = {"Đầu", "Khúc giữa", "Đuôi", "Phi lê"};
    if (large)
      for (int i = 0; i < parts.length(); i++)
        if (parts.optInt(i) > 0) {
          Listing variant =
              fishVariant(
                  base,
                  family + " · " + cuts[i],
                  family,
                  "portion",
                  cuts[i],
                  0,
                  source,
                  parts.optInt(i),
                  day);
          enabled.add(variant.id);
        }
    for (Listing item : listings)
      if (item.shop.equals(base.shop)
          && item.fishFamily.equals(family)
          && !enabled.contains(item.id)) {
        Listing.DailyStock previous = item.offer(day);
        saveDailyListing(item, day, previous.price, false, previous.quantity, previous.lowStock);
      }
    save();
    return true;
  }

  private Listing fishVariant(
      Listing base,
      String name,
      String family,
      String mode,
      String size,
      int grams,
      int source,
      int price,
      String day) {
    Listing item = null;
    for (Listing l : listings)
      if (l.shop.equals(base.shop) && l.name.equals(name)) {
        item = l;
        break;
      }
    int next = nextListingId();
    if (item == null) {
      saveListing(null, name, price, base.department, "kg");
      item = listing(next);
    }
    item.fishFamily = family;
    item.fishMode = mode;
    item.fishSize = size;
    item.fishGrams = grams;
    item.sourceId = source;
    item.photo = base.photo;
    item.brand = base.brand;
    if (!day.equals(SaleDay.date(0)) && item.days.isEmpty())
      item.days.put(SaleDay.date(0), new Listing.DailyStock(price, false, 0, 1, price, 0));
    saveDailyListing(item, day, price, true, -1, 1000);
    return item;
  }

  public boolean setListingPhoto(Listing item, String source) {
    if (item == null || !item.shop.equals(sellerId())) return false;
    if (RemoteActions.enabled()) {
      RemoteActions.send("setListingPhoto", item.id, source);
      return true;
    }
    item.photo = source;
    save();
    return true;
  }

  public String[] sellerFullProfile() {
    String[] old = sellerProfile(),
        full = new String[] {old[0], old[1], "", accounts.phone(), "", "", "", "", ""};
    System.arraycopy(old, 0, full, 0, Math.min(old.length, full.length));
    return full;
  }

  public boolean publishedImage(String source) {
    if (sellerProfile.length >= 9
        && (source.equals(sellerProfile[7]) || source.equals(sellerProfile[8]))) return true;
    for (Listing listing : listings)
      if (source.equals(listing.photo)) {
        AdminStore.Partner owner = admin.partner(listing.shop);
        if (owner != null && owner.status == AdminStore.PartnerStatus.APPROVED) return true;
      }
    for (AdminStore.Partner partner : admin.partners)
      if (!partner.driver
          && partner.status == AdminStore.PartnerStatus.APPROVED
          && partner.profile != null
          && partner.profile.length >= 9
          && (source.equals(partner.profile[7]) || source.equals(partner.profile[8]))) return true;
    return false;
  }

  public String[] sellerProfile() {
    AdminStore.Partner partner = profilePartner(false);
    if (partner == null) return sellerProfile.clone();
    return partner.profile == null
        ? new String[] {partner.name, partner.detail.split(" · ", 2)[0]}
        : partner.profile.clone();
  }

  public String[] driverProfile() {
    AdminStore.Partner partner = profilePartner(true);
    if (partner == null) return driverProfile.clone();
    if (partner.profile != null) return partner.profile.clone();
    String[] detail = partner.detail.split(" · ", 2);
    return detail.length == 2
        ? new String[] {partner.name, detail[1], detail[0]}
        : new String[] {partner.name, detail[0], "Xe máy"};
  }

  public String[] driverFullProfile() {
    String[] current = driverProfile(), full = java.util.Arrays.copyOf(current, 4);
    if (full[3] == null) full[3] = "";
    return full;
  }

  public void saveSellerProfile(String[] values) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveSellerProfile", (Object) values);
      return;
    }
    AdminStore.Partner partner = profilePartner(false);
    if (partner == null) {
      sellerProfile = values.clone();
      save();
    } else {
      savePartnerProfile(partner, values);
    }
  }

  public void saveDriverProfile(String[] values) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("saveDriverProfile", (Object) values);
      return;
    }
    AdminStore.Partner partner = profilePartner(true);
    if (partner == null) {
      driverProfile = values.clone();
      save();
    } else {
      savePartnerProfile(partner, values);
    }
  }

  private AdminStore.Partner profilePartner(boolean driver) {
    AdminStore.Partner partner = accounts.partner();
    if (partner == null || partner.driver != driver || partner.id.equals(driver ? "T01" : "S01"))
      return null;
    return partner;
  }

  private void savePartnerProfile(AdminStore.Partner partner, String[] values) {
    partner.profile = values.clone();
    admin.save();
  }

  public boolean add(int id, int quantity, String note) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("add", id, quantity, note);
      return true;
    }
    boolean added = mergeCart(id, quantity, note.trim());
    if (added) save();
    return added;
  }

  public int addAll(List<Line> lines) {
    if (RemoteActions.enabled()) {
      JSONArray items = new JSONArray();
      for (Line line : lines)
        items.put(new JSONArray().put(line.productId).put(line.quantity).put(line.note));
      RemoteActions.send("addAll", items);
      return lines.size();
    }
    int added = 0;
    for (Line line : lines) {
      if (mergeCart(line.productId, line.quantity, line.preparationNote())) added++;
    }
    if (added > 0) save();
    return added;
  }

  // gộp các dòng cùng món và cùng ghi chú, trong giới hạn mua của món
  private boolean mergeCart(int id, int quantity, String note) {
    Product item = marketProduct(id);
    if (item == null || item.price == 0 || quantity < 1 || quantity > cartRoom(item)) return false;
    for (Line line : cart) {
      if (line.productId == id && line.note.trim().equals(note)) {
        line.quantity += quantity;
        line.selected = true;
        return true;
      }
    }
    cart.add(new Line(item, 0, quantity, note, item.price));
    return true;
  }

  public int cartRoom(int productId) {
    Product item = marketProduct(productId);
    return item == null ? 0 : cartRoom(item);
  }

  private int cartRoom(Product item) {
    int room = item.amountLimit();
    for (Line line : cart) {
      if (line.productId == item.id) room -= line.quantity;
    }
    return Math.max(0, room);
  }

  public boolean setCartQuantity(Line line, int quantity) {
    if (quantity < 1
        || quantity > line.quantity + cartRoom(line.productId)
        || quantity == line.quantity
        || !cart.contains(line)) return false;
    if (RemoteActions.enabled())
      RemoteActions.draft("setCartQuantity", cart.indexOf(line), quantity);
    line.quantity = quantity;
    save();
    return true;
  }

  public void setCartNote(Line line, String note) {
    if (RemoteActions.enabled()) RemoteActions.draft("setCartNote", cart.indexOf(line), note);
    if (line.note.equals(note) || !cart.contains(line)) return;
    line.note = note;
    save();
  }

  public boolean removeCartLine(Line line) {
    if (RemoteActions.enabled()) {
      RemoteActions.send("removeCartLine", cart.indexOf(line));
      return true;
    }
    if (!cart.remove(line)) return false;
    save();
    return true;
  }

  // chốt các dòng đã chọn và giữ lại các dòng chưa chọn trong giỏ
  public Order placeOrder() {
    if (RemoteActions.enabled()) {
      RemoteActions.send("placeOrder");
      return checkoutPreview();
    }
    return placeOrder(DeliveryWindows.now());
  }

  public Order placeOrder(long now) {
    refreshCartPrices();
    List<Line> selected = selectedCartLines();
    DeliveryWindows.Slot slot = selectedSlot(now);
    if (!canCheckout() || slot == null) return null;
    Order order = planOrder(selected);
    if (walletBalance() < order.hold()) return null;
    order.scheduledWindow = DeliveryWindows.label(deliveryDay) + " · " + deliveryWindow;
    order.deliveryDeadline = slot.deadline(deliveryDay);
    order.placedAt = now;
    order.dispatchAt = now + DISPATCH_DELAY_MS;
    order.walletCharged = true;
    order.customerPhone = accounts.phone();
    orders.add(order);
    cart.removeAll(selected);
    save();
    return order;
  }

  // lưu trạng thái mẫu để có thể mở lại giỏ và đơn sau khi thoát ứng dụng
  public void save() {
    try {
      JSONObject state = new JSONObject();
      state
          .put("driverOnline", driverOnline)
          .put("address", address)
          .put("stock", stock)
          .put("deliveryDay", deliveryDay)
          .put("deliveryWindow", deliveryWindow);
      wallet.writeState(state);
      accounts.writeState(state);
      state.put("sellerProfile", new JSONArray(Arrays.asList(sellerProfile)));
      state.put("driverProfile", new JSONArray(Arrays.asList(driverProfile)));
      state.put("cart", writeLines(cart));
      JSONArray addressList = new JSONArray();
      for (Address entry : addresses) addressList.put(writeAddress(entry));
      state.put("addresses", addressList);
      state.put("orders", orders.writeState());
      orders.writePayouts(state);
      JSONArray inventory = new JSONArray();
      for (Listing entry : listings)
        inventory.put(
            new JSONObject()
                .put("id", entry.id)
                .put("name", entry.name)
                .put("price", entry.price)
                .put("department", entry.department)
                .put("unit", entry.unit)
                .put("stock", entry.available)
                .put("productId", entry.productId)
                .put("sellerId", entry.shop)
                .put("areas", entry.areas)
                .put("brand", entry.brand)
                .put("packSize", entry.packSize)
                .put("photo", entry.photo)
                .put("days", writeSaleDays(entry))
                .put("fishFamily", entry.fishFamily)
                .put("fishMode", entry.fishMode)
                .put("fishSize", entry.fishSize)
                .put("fishGrams", entry.fishGrams)
                .put("sourceId", entry.sourceId));
      state.put("listings", inventory);
      preferences.edit().putString("java_demo_state", state.toString()).apply();
    } catch (JSONException error) {
      Log.w("GrocerGo", "Could not save demo data", error);
    }
  }

  private void restore() {
    String saved = preferences.getString("java_demo_state", "");
    if (saved.isEmpty()) return;
    try {
      JSONObject state = new JSONObject(saved);
      List<Address> savedAddresses = new ArrayList<>();
      JSONArray addressList = state.getJSONArray("addresses");
      for (int i = 0; i < addressList.length(); i++) {
        Address entry = readAddress(addressList.getJSONObject(i));
        if (entry.point == null) {
          GeoPoint sample =
              entry.street.startsWith("18 Đường số 12,")
                  ? THAO_DIEN
                  : entry.street.startsWith("42 Quốc Hương,") ? AN_KHANH : null;
          if (sample != null) entry = new Address(entry.name, entry.street, entry.tenths, sample);
        }
        savedAddresses.add(entry);
      }
      if (!savedAddresses.isEmpty()) {
        addresses.clear();
        addresses.addAll(savedAddresses);
      }
      address = bounded(state.optInt("address"), addresses.size());
      stock = bounded(state.optInt("stock"), STOCK.length);
      driverOnline = state.optBoolean("driverOnline", true);
      deliveryDay = state.optLong("deliveryDay");
      deliveryWindow = state.optString("deliveryWindow");
      wallet.restoreState(state);
      accounts.restoreState(state);
      sellerProfile = readStrings(state.optJSONArray("sellerProfile"), sellerProfile);
      driverProfile = readStrings(state.optJSONArray("driverProfile"), driverProfile);
      orders.restoreState(state.getJSONArray("orders"));
      orders.restorePayouts(state);
      restoreInventory(state.optJSONArray("listings"));
      for (Line line : readLines(state.getJSONArray("cart")))
        cart.add(cartLine(line, line.quantity));
    } catch (JSONException | IllegalArgumentException error) {
      Log.w("GrocerGo", "Could not restore demo data", error);
      defaults();
    }
  }

  private static String[] readStrings(JSONArray json, String[] fallback) {
    if (json == null || json.length() < fallback.length) return fallback;
    int count =
        fallback.length == 2 && json.length() == 9
            ? 9
            : fallback.length == 3 && json.length() == 4 ? 4 : fallback.length;
    String[] result = new String[count];
    for (int i = 0; i < result.length; i++)
      result[i] = json.optString(i, i < fallback.length ? fallback[i] : "");
    return result;
  }

  // đọc danh mục đã lưu và chuyển dữ liệu từ các bản cũ nếu cần
  private void restoreInventory(JSONArray inventory) throws JSONException {
    if (inventory == null || inventory.length() == 0) return;
    if (inventory.getJSONObject(0).has("sellerId")) {
      listings.clear();
      for (int i = 0; i < inventory.length(); i++) {
        JSONObject item = inventory.getJSONObject(i);
        Listing listing =
            new Listing(
                item.getInt("id"),
                item.getInt("productId"),
                item.getString("sellerId"),
                item.optInt("areas", DemoOffers.BOTH),
                item.getString("name"),
                item.getInt("price"),
                bounded(item.optInt("department"), Listing.DEPARTMENTS.length),
                item.getString("unit"),
                item.optBoolean("stock", true));
        listing.fishFamily = item.optString("fishFamily");
        listing.fishMode = item.optString("fishMode");
        listing.fishSize = item.optString("fishSize");
        listing.fishGrams = item.optInt("fishGrams");
        listing.sourceId = item.optInt("sourceId");
        listing.brand = item.optString("brand");
        listing.packSize = item.optString("packSize");
        listing.photo = item.optString("photo");
        JSONObject days = item.optJSONObject("days");
        if (days != null) {
          Iterator<String> keys = days.keys();
          while (keys.hasNext()) {
            String day = keys.next();
            JSONObject d = days.getJSONObject(day);
            listing.days.put(
                day,
                new Listing.DailyStock(
                    d.getInt("price"),
                    d.getBoolean("available"),
                    d.optInt("quantity", -1),
                    d.optInt("lowStock", 1),
                    d.optInt("previousPrice", d.getInt("price")),
                    d.optLong("updatedAt")));
          }
        }
        listings.add(listing);
      }
      // thêm món mẫu mới và giữ giá, trạng thái tồn kho đã chỉnh
      for (Listing item : DemoOffers.catalogAdditions()) {
        boolean exists =
            listings.stream()
                .anyMatch(
                    entry ->
                        entry.id == item.id
                            || (entry.shop.equals(item.shop)
                                && entry.department == item.department
                                && entry.unit.equals(item.unit)
                                && searchKey(entry.name).equals(searchKey(item.name))));
        if (!exists) listings.add(item);
      }
      return;
    }
    // giữ các chỉnh sửa trong danh mục cũ khi gắn món với gian hàng mẫu
    for (int i = 0; i < inventory.length(); i++) {
      JSONObject item = inventory.getJSONObject(i);
      int id = item.getInt("id");
      Listing seed = null;
      for (Listing listing : listings)
        if (listing.id == id && id <= 6) {
          seed = listing;
          break;
        }
      int price = item.getInt("price");
      int department =
          bounded(
              item.optInt("department", seed == null ? 3 : seed.department),
              Listing.DEPARTMENTS.length);
      String unit =
          item.optString("unit", seed == null ? "kg" : id == 6 ? "kg" : weight(product(id).grams));
      if (seed != null) {
        if (unit.equals(weight(product(id).grams)) || (id == 6 && unit.equals("kg"))) {
          unit = seed.unit;
          if (id != 6) price = price * 1000 / product(id).grams;
        }
        seed.name = item.getString("name");
        if (!seed.unit.equals(unit)) seed.productId = nextListingId();
        seed.unit = unit;
        seed.price = price;
        seed.department = department;
        seed.available = item.optBoolean("stock", true);
      } else {
        int next = nextListingId();
        listings.add(
            new Listing(
                next,
                next,
                "S01",
                DemoOffers.BOTH,
                item.getString("name"),
                price,
                department,
                unit,
                item.optBoolean("stock", true)));
      }
    }
  }

  private JSONObject writeSaleDays(Listing listing) throws JSONException {
    JSONObject result = new JSONObject();
    for (Map.Entry<String, Listing.DailyStock> entry : listing.days.entrySet()) {
      Listing.DailyStock d = entry.getValue();
      result.put(
          entry.getKey(),
          new JSONObject()
              .put("price", d.price)
              .put("available", d.available)
              .put("quantity", d.quantity)
              .put("lowStock", d.lowStock)
              .put("previousPrice", d.previousPrice)
              .put("updatedAt", d.updatedAt));
    }
    return result;
  }

  private int nextListingId() {
    int next = 1;
    for (Listing listing : listings)
      next = Math.max(next, Math.max(listing.id, listing.productId) + 1);
    return next;
  }
}
