package com.example.grocergo.data;

import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import static com.example.grocergo.util.Formatters.weight;
import static com.example.grocergo.util.Formatters.searchKey;

import static com.example.grocergo.data.DemoOrderJson.*;
import static com.example.grocergo.model.MarketData.*;

// quản lý giỏ hàng, địa chỉ, danh mục và ví mẫu trên thiết bị
public final class DemoStore {
    static final long DISPATCH_DELAY_MS=15_000L;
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
    private String deliveryWindow="";

    public DemoStore(SharedPreferences preferences) {
        this.preferences=preferences;
        admin=new AdminStore(preferences);
        accounts=new DemoAccounts(admin,this::save);
        orders=new DemoOrders(accounts,this::save);
        wallet=new DemoWallet(accounts,orders,this::save);
        defaults();
        restore();
        if(orders.startSampleComplaintWindow(System.currentTimeMillis())) save();
    }

    private void defaults() {
        addresses.clear(); listings.clear(); cart.clear(); wallet.reset();
        accounts.reset();
        address=stock=0;
        deliveryDay=0;
        deliveryWindow="";
        addresses.add(new Address("Nhà","18 Đường số 12, Thảo Điền, TP.HCM",24,THAO_DIEN));
        addresses.add(new Address("Văn phòng","42 Quốc Hương, An Khánh, TP.HCM",32,AN_KHANH));
        orders.reset(addresses.get(0));
        listings.addAll(DemoOffers.seed());
    }

    public Address address() { return addresses.get(address); }
    public List<Address> deliveryAddresses() { return Collections.unmodifiableList(addresses); }
    public List<Line> cartLines() { return cartView; }
    public DemoOrders orders() { return orders; }
    public DemoWallet wallet() { return wallet; }
    public AdminStore admin() { return admin; }
    // chỉ lấy các sản phẩm do gian hàng đang đăng nhập quản lý
    public List<Listing> sellerListings() {
        List<Listing> owned=new ArrayList<>();
        for(Listing listing:listings) if(listing.shop.equals(sellerId())) owned.add(listing);
        return owned;
    }

    private String sellerId() {
        AdminStore.Partner partner=accounts.partner();
        return partner!=null && !partner.driver?partner.id:"S01";
    }

    // lấy các dòng đã chọn để xác nhận đơn và tính tiền tạm giữ
    public List<Line> selectedCartLines() {
        List<Line> selected=new ArrayList<>();
        for(Line line:cart) if(line.selected) selected.add(line);
        return selected;
    }

    public void selectCartLine(Line line,boolean selected) {
        if(RemoteActions.enabled()) { RemoteActions.send("selectCartLine",cart.indexOf(line),selected); return; }
        if(!cart.contains(line) || line.selected==selected) return;
        line.selected=selected;
        save();
    }

    public void selectAllCartLines(boolean selected) {
        if(RemoteActions.enabled()) { RemoteActions.send("selectAllCartLines",selected); return; }
        for(Line line:cart) line.selected=selected && estimatedPrice(line.productId)>0;
        save();
    }

    public Order checkoutPreview() { return planOrder(selectedCartLines()); }

    public int selectedAddress() { return address; }
    public int selectedStockOption() { return stock; }
    public long deliveryDay(long now) {
        long today=DeliveryWindows.day(now,0);
        return deliveryDay>=today && deliveryDay<=DeliveryWindows.day(now,2)?deliveryDay:today;
    }

    public String deliveryWindow() { return deliveryWindow; }

    public List<DeliveryWindows.Slot> deliverySlots() {
        boolean fresh=cart.stream().anyMatch(line -> line.selected && !isDryDepartment(line.product().department));
        return DeliveryWindows.slots(fresh,admin.areas);
    }

    public boolean hasValidDelivery(long now) {
        return selectedSlot(now)!=null;
    }

    private DeliveryWindows.Slot selectedSlot(long now) {
        if(deliveryDay!=deliveryDay(now)) return null;
        for(DeliveryWindows.Slot slot:deliverySlots()) {
            if(slot.label.equals(deliveryWindow) && slot.available(deliveryDay,now)) return slot;
        }
        return null;
    }

    public void chooseDelivery(long day,String window) {
        if(RemoteActions.enabled()) { RemoteActions.send("chooseDelivery",day,window); return; }
        deliveryDay=day;
        deliveryWindow=window;
        save();
    }

    public void selectAddress(int index) {
        if(RemoteActions.enabled()) { RemoteActions.send("selectAddress",index); return; }
        address=index;
        refreshCartPrices();
        save();
    }
    public void selectStockOption(int index) {
        if(RemoteActions.enabled()) { RemoteActions.send("selectStockOption",index); return; } stock=index; save(); }

    public void saveDeliveryAddress(int index,String name,String street,GeoPoint point) {
        if(RemoteActions.enabled()) { RemoteActions.send("saveDeliveryAddress",index,name,street,point.lat,point.lon); return; }
        Address entry=new Address(name,street,28,point);
        if(index<0) {
            addresses.add(entry);
            address=addresses.size()-1;
        } else addresses.set(index,entry);
        refreshCartPrices();
        save();
    }

    public DemoAccounts accounts() { return accounts; }
    public Listing listing(int id) {
        String seller=sellerId();
        for(Listing listing:listings) if(listing.id==id && listing.shop.equals(seller)) return listing;
        return null;
    }

    // gom các gian hàng đủ điều kiện theo mã sản phẩm để tính giá trung bình
    public List<Product> marketCatalog() {
        Map<Integer,List<Listing>> offers=new LinkedHashMap<>();
        for(Listing listing:listings) {
            if(eligible(listing,address())) offers.computeIfAbsent(listing.productId,id -> new ArrayList<>()).add(listing);
        }
        List<Product> products=new ArrayList<>();
        for(List<Listing> matches:offers.values()) products.add(quoteProduct(matches));
        return products;
    }

    public static final class ShopStock {
        public final String name;
        public final List<Product> products;

        private ShopStock(List<Product> products) {
            name=products.get(0).shop;
            this.products=Collections.unmodifiableList(products);
        }
    }

    // giữ danh mục từng sạp dựa trên tồn kho và địa chỉ đang chọn
    public List<ShopStock> marketStockByShop() {
        Map<String,List<Product>> productsByShop=new LinkedHashMap<>();
        Address delivery=address();
        for(Listing listing:listings) {
            if(!eligible(listing,delivery)) continue;
            Product product=DemoOffers.snapshot(listing,shopName(listing),listing.price);
            productsByShop.computeIfAbsent(listing.shop,id -> new ArrayList<>()).add(product);
        }
        List<ShopStock> shops=new ArrayList<>();
        for(List<Product> products:productsByShop.values()) shops.add(new ShopStock(products));
        return shops;
    }

    // giữ thông tin mô tả món khi vùng giao hiện tại không còn gian hàng bán
    public Product marketProduct(int id) {
        Listing fallback=null;
        List<Listing> offers=new ArrayList<>();
        for(Listing listing:listings) {
            if(listing.productId!=id) continue;
            if(eligible(listing,address())) offers.add(listing);
            if(fallback==null) fallback=listing;
        }
        if(!offers.isEmpty()) return quoteProduct(offers);
        return fallback==null?null:DemoOffers.snapshot(fallback,shopName(fallback),0);
    }

    private Product quoteProduct(List<Listing> offers) {
        Listing first=offers.get(0);
        long total=0;
        for(Listing listing:offers) total+=listing.price;
        int average=(int)((total+offers.size()/2)/offers.size());
        return DemoOffers.snapshot(first,shopName(first),average);
    }

    private String shopName(Listing listing) {
        AdminStore.Partner partner=admin.partner(listing.shop);
        return partner==null?"":partner.name;
    }

    private boolean eligible(Listing listing,Address delivery) {
        AdminStore.Partner partner=admin.partner(listing.shop);
        if(!listing.available || listing.price<=0 || partner==null || partner.driver
                || partner.status!=AdminStore.PartnerStatus.APPROVED) return false;
        AdminStore.Area area=deliveryArea(delivery);
        if(area==null || !area.active) return false;
        boolean dry=isDryDepartment(listing.department+1);
        if(!dry && (listing.areas & DemoOffers.area(delivery))==0) return false;
        int limit=dry?area.dryRadius:area.freshRadius;
        GeoPoint point=deliveryPoint(delivery);
        return point.distanceTo(area.center)<=limit && point.distanceTo(DemoOffers.shopPoint(partner))<=limit;
    }

    private AdminStore.Area deliveryArea(Address delivery) {
        GeoPoint point=deliveryPoint(delivery);
        AdminStore.Area closest=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(AdminStore.Area area:admin.areas) {
            if(area.center==null) continue;
            double distance=point.distanceTo(area.center);
            if(distance<nearest) {
                closest=area;
                nearest=distance;
            }
        }
        return closest;
    }

    private GeoPoint deliveryPoint(Address delivery) {
        if(delivery.point!=null) return delivery.point;
        return DemoOffers.area(delivery)==DemoOffers.THAO_DIEN?THAO_DIEN:AN_KHANH;
    }

    private double distance(Listing listing,Address delivery) {
        return deliveryPoint(delivery).distanceTo(DemoOffers.shopPoint(admin.partner(listing.shop)));
    }

    // phân sạp dự kiến trước khi tính phí giao và khóa giá cho đơn
    private Order planOrder(List<Line> selected) {
        Address delivery=address();
        List<Listing> assignments=new ArrayList<>();
        Map<String,Integer> shops=new LinkedHashMap<>();
        for(Line line:selected) {
            Listing offer=chooseOffer(line,delivery,shops.keySet(),null,"");
            assignments.add(offer);
            if(offer!=null) shops.merge(shopName(offer),1,Integer::sum);
        }
        if(shops.size()>3) {
            List<String> ranked=new ArrayList<>(shops.keySet());
            ranked.sort((a,b) -> Integer.compare(shops.get(b),shops.get(a)));
            Set<String> retained=new LinkedHashSet<>(ranked.subList(0,3));
            for(int i=0;i<assignments.size();i++) {
                Listing offer=assignments.get(i);
                if(offer!=null && !retained.contains(shopName(offer)))
                    assignments.set(i,chooseOffer(selected.get(i),delivery,retained,retained,""));
            }
        }
        List<Line> lines=new ArrayList<>();
        Map<String,GeoPoint> points=new LinkedHashMap<>();
        for(int i=0;i<selected.size();i++) {
            Line line=selected.get(i);
            Listing offer=assignments.get(i);
            String shop=offer==null?"":shopName(offer);
            Product item=offer==null?line.product().atShop("",line.unitPrice):DemoOffers.snapshot(offer,shop,offer.price);
            lines.add(new Line(item,0,line.quantity,line.note,item.price));
            if(offer!=null) points.put(shop,DemoOffers.shopPoint(admin.partner(offer.shop)));
        }
        Order order=new Order(orders.latestNumber()+1,lines,delivery,0,stock,0,admin.fees);
        order.lockedPrices=true;
        order.shopPoints.putAll(points);
        order.rebuildStops();
        return order;
    }

    private Listing chooseOffer(Line line,Address delivery,Set<String> preferred,Set<String> allowed,String excluded) {
        boolean dry=isDryDepartment(line.product().department);
        List<Listing> candidates=new ArrayList<>();
        for(Listing listing:listings) {
            if(listing.productId!=line.productId || !eligible(listing,delivery)) continue;
            String shop=shopName(listing);
            if(shop.equals(excluded) || (allowed!=null && !allowed.contains(shop))) continue;
            if(dry || listing.price*100L<=line.unitPrice*120L) candidates.add(listing);
        }
        if(candidates.isEmpty()) return null;
        if(!dry) {
            double highest=0;
            for(Listing listing:candidates) highest=Math.max(highest,orders.sellerRating(shopName(listing)));
            double minimum=Math.min(4,highest);
            candidates.removeIf(listing -> orders.sellerRating(shopName(listing))<minimum);
        }
        if(!preferred.isEmpty() && candidates.stream().anyMatch(listing -> preferred.contains(shopName(listing)))
                && (!dry || !excluded.isEmpty()))
            candidates.removeIf(listing -> !preferred.contains(shopName(listing)));
        candidates.sort(Comparator.comparingDouble(listing -> distance(listing,delivery)));
        Listing nearest=candidates.get(0);
        if(dry) return nearest;
        double nearestDistance=distance(nearest,delivery);
        for(Listing listing:candidates) {
            if(distance(listing,delivery)-nearestDistance>=0.5) break;
            if(orders.sellerRating(shopName(listing))>orders.sellerRating(shopName(nearest))) nearest=listing;
        }
        return nearest;
    }

    public List<String> reportOutOfStock(Order order,int stop,int line) {
        if(RemoteActions.enabled()) { RemoteActions.send("reportOutOfStock",order.number(),stop,line); return Collections.emptyList(); }
        if(!order.canReportStock(stop,line)) return Collections.emptyList();
        Set<String> remaining=new LinkedHashSet<>();
        for(Stop entry:order.stops()) if(entry.lines.size()>1 || !entry.lines.contains(line)) remaining.add(entry.shop);
        Listing replacement=chooseOffer(order.line(line),order.address(),remaining,remaining.size()>=3?remaining:null,
            order.assignedShop(line));
        List<String> clearedPhotos=order.reportStock(stop,line,replacement==null?"":shopName(replacement),replacement==null?0:replacement.price,
            replacement==null?null:DemoOffers.shopPoint(admin.partner(replacement.shop)));
        if(order.stage()==Stage.CANCELLED) order.cancelledAt=System.currentTimeMillis();
        save();
        return clearedPhotos;
    }

    public int estimatedPrice(int productId) {
        Product item=marketProduct(productId);
        return item==null?0:item.price;
    }

    public boolean canCheckout() {
        boolean selected=false;
        for(Line line:cart) {
            if(!line.selected) continue;
            if(estimatedPrice(line.productId)<=0) return false;
            selected=true;
        }
        return selected;
    }

    public int walletBalance() { return wallet.balance(); }

    public Line cartLine(Line original,int amount) {
        Product offered=marketProduct(original.productId);
        boolean deliverable=offered!=null && offered.price>0;
        Line line=new Line(deliverable?offered:original.product(),0,amount,original.preparationNote(),
            deliverable?offered.price:original.unitPrice);
        line.selected=original.selected;
        return line;
    }

    public void refreshCartPrices() {
        for(int i=0;i<cart.size();i++) cart.set(i,cartLine(cart.get(i),cart.get(i).quantity));
    }

    public boolean saveListing(Listing listing,String name,int price,int department,String unit) {
        if(RemoteActions.enabled()) { RemoteActions.send("saveListing",listing==null?-1:listing.id,name,price,department,unit); return true; }
        String owner=sellerId();
        if(listing!=null && !listing.shop.equals(owner)) return false;
        String key=searchKey(name);
        int productId=0, nextId=nextListingId();
        for(Listing entry:listings) {
            if(entry.department==department && entry.unit.equals(unit) && searchKey(entry.name).equals(key)) {
                if(entry!=listing && entry.shop.equals(owner)) return false;
                productId=entry.productId;
            }
        }
        if(productId==0) {
            boolean sameBasis=listing!=null && listing.unit.equals(unit) && listing.department==department;
            boolean shared=sameBasis && listings.stream().anyMatch(other -> other!=listing && other.productId==listing.productId);
            productId=sameBasis && !shared?listing.productId:nextId;
        }
        if(listing==null) listings.add(new Listing(nextId,productId,owner,DemoOffers.BOTH,name,price,department,unit,true));
        else {
            listing.productId=productId;
            listing.name=name;
            listing.price=price;
            listing.department=department;
            listing.unit=unit;
        }
        refreshCartPrices();
        save();
        return true;
    }

    public void setListingAvailability(Listing listing,boolean available) {
        if(RemoteActions.enabled()) { RemoteActions.send("setListingAvailability",listing.id,available); return; }
        if(!listing.shop.equals(sellerId())) return;
        listing.available=available;
        refreshCartPrices();
        save();
    }

    public String[] sellerProfile() {
        AdminStore.Partner partner=profilePartner(false);
        if(partner==null) return sellerProfile.clone();
        return partner.profile==null?new String[]{partner.name,partner.detail.split(" · ",2)[0]}:partner.profile.clone();
    }

    public String[] driverProfile() {
        AdminStore.Partner partner=profilePartner(true);
        if(partner==null) return driverProfile.clone();
        if(partner.profile!=null) return partner.profile.clone();
        String[] detail=partner.detail.split(" · ",2);
        return detail.length==2?new String[]{partner.name,detail[1],detail[0]}:new String[]{partner.name,detail[0],"Xe máy"};
    }

    public void saveSellerProfile(String[] values) {
        if(RemoteActions.enabled()) { RemoteActions.send("saveSellerProfile",(Object)values); return; }
        AdminStore.Partner partner=profilePartner(false);
        if(partner==null) {
            sellerProfile=values.clone();
            save();
        } else {
            savePartnerProfile(partner,values);
        }
    }

    public void saveDriverProfile(String[] values) {
        if(RemoteActions.enabled()) { RemoteActions.send("saveDriverProfile",(Object)values); return; }
        AdminStore.Partner partner=profilePartner(true);
        if(partner==null) {
            driverProfile=values.clone();
            save();
        } else {
            savePartnerProfile(partner,values);
        }
    }

    private AdminStore.Partner profilePartner(boolean driver) {
        AdminStore.Partner partner=accounts.partner();
        if(partner==null || partner.driver!=driver || partner.id.equals(driver?"T01":"S01")) return null;
        return partner;
    }

    private void savePartnerProfile(AdminStore.Partner partner,String[] values) {
        partner.profile=values.clone();
        admin.save();
    }

    public boolean add(int id, int quantity, String note) {
        if(RemoteActions.enabled()) { RemoteActions.send("add",id,quantity,note); return true; }
        boolean added=mergeCart(id,quantity,note.trim());
        if(added) save();
        return added;
    }

    public int addAll(List<Line> lines) {
        if(RemoteActions.enabled()) { JSONArray items=new JSONArray(); for(Line line:lines)items.put(new JSONArray().put(line.productId).put(line.quantity).put(line.note)); RemoteActions.send("addAll",items); return lines.size(); }
        int added=0;
        for(Line line:lines) {
            if(mergeCart(line.productId,line.quantity,line.preparationNote())) added++;
        }
        if(added>0) save();
        return added;
    }

    // gộp các dòng cùng món và cùng ghi chú, trong giới hạn mua của món
    private boolean mergeCart(int id, int quantity, String note) {
        Product item=marketProduct(id);
        if(item==null || item.price==0 || quantity<1 || quantity>cartRoom(item)) return false;
        for (Line line : cart) {
            if (line.productId==id && line.note.trim().equals(note)) {
                line.quantity+=quantity;
                line.selected=true;
                return true;
            }
        }
        cart.add(new Line(item,0,quantity,note,item.price));
        return true;
    }

    public int cartRoom(int productId) {
        Product item=marketProduct(productId);
        return item==null?0:cartRoom(item);
    }

    private int cartRoom(Product item) {
        int room=item.amountLimit();
        for(Line line:cart) {
            if(line.productId==item.id) room-=line.quantity;
        }
        return Math.max(0,room);
    }

    public boolean setCartQuantity(Line line,int quantity) {
        if(quantity<1 || quantity>line.quantity+cartRoom(line.productId)
                || quantity==line.quantity || !cart.contains(line)) return false;
        if(RemoteActions.enabled()) RemoteActions.draft("setCartQuantity",cart.indexOf(line),quantity);
        line.quantity=quantity;
        save();
        return true;
    }

    public void setCartNote(Line line,String note) {
        if(RemoteActions.enabled()) RemoteActions.draft("setCartNote",cart.indexOf(line),note);
        if(line.note.equals(note) || !cart.contains(line)) return;
        line.note=note;
        save();
    }

    public boolean removeCartLine(Line line) {
        if(RemoteActions.enabled()) { RemoteActions.send("removeCartLine",cart.indexOf(line)); return true; }
        if(!cart.remove(line)) return false;
        save();
        return true;
    }

    // chốt các dòng đã chọn và giữ lại các dòng chưa chọn trong giỏ
    public Order placeOrder() {
        if(RemoteActions.enabled()) { RemoteActions.send("placeOrder"); return checkoutPreview(); }
        refreshCartPrices();
        long now=System.currentTimeMillis();
        List<Line> selected=selectedCartLines();
        DeliveryWindows.Slot slot=selectedSlot(now);
        if(!canCheckout() || slot==null) return null;
        Order order=planOrder(selected);
        if(walletBalance()<order.hold()) return null;
        order.scheduledWindow=DeliveryWindows.label(deliveryDay)+" · "+deliveryWindow;
        order.deliveryDeadline=slot.deadline(deliveryDay);
        order.placedAt=now;
        order.dispatchAt=now+DISPATCH_DELAY_MS;
        order.walletCharged=true;
        order.customerPhone=accounts.phone();
        orders.add(order);
        cart.removeAll(selected);
        save();
        return order;
    }

    // lưu trạng thái mẫu để có thể mở lại giỏ và đơn sau khi thoát ứng dụng
    public void save() {
        try {
            JSONObject state=new JSONObject();
            state.put("address",address).put("stock",stock)
                .put("deliveryDay",deliveryDay).put("deliveryWindow",deliveryWindow);
            wallet.writeState(state);
            accounts.writeState(state);
            state.put("sellerProfile",new JSONArray(Arrays.asList(sellerProfile)));
            state.put("driverProfile",new JSONArray(Arrays.asList(driverProfile)));
            state.put("cart",writeLines(cart));
            JSONArray addressList=new JSONArray();
            for(Address entry:addresses) addressList.put(writeAddress(entry));
            state.put("addresses",addressList);
            state.put("orders",orders.writeState());
            JSONArray inventory=new JSONArray();
            for(Listing entry:listings) inventory.put(new JSONObject().put("id",entry.id).put("name",entry.name)
                .put("price",entry.price).put("department",entry.department).put("unit",entry.unit).put("stock",entry.available)
                .put("productId",entry.productId).put("sellerId",entry.shop).put("areas",entry.areas));
            state.put("listings",inventory);
            preferences.edit().putString("java_demo_state",state.toString()).apply();
        } catch (JSONException error) { Log.w("GrocerGo","Could not save demo data",error); }
    }

    private void restore() {
        String saved=preferences.getString("java_demo_state","");
        if(saved.isEmpty()) return;
        try {
            JSONObject state=new JSONObject(saved);
            List<Address> savedAddresses=new ArrayList<>();
            JSONArray addressList=state.getJSONArray("addresses");
            for(int i=0;i<addressList.length();i++) {
                Address entry=readAddress(addressList.getJSONObject(i));
                if(entry.point==null) {
                    GeoPoint sample=entry.street.startsWith("18 Đường số 12,")?THAO_DIEN:
                        entry.street.startsWith("42 Quốc Hương,")?AN_KHANH:null;
                    if(sample!=null) entry=new Address(entry.name,entry.street,entry.tenths,sample);
                }
                savedAddresses.add(entry);
            }
            if (!savedAddresses.isEmpty()) { addresses.clear(); addresses.addAll(savedAddresses); }
            address=bounded(state.optInt("address"),addresses.size());
            stock=bounded(state.optInt("stock"),STOCK.length);
            deliveryDay=state.optLong("deliveryDay");
            deliveryWindow=state.optString("deliveryWindow");
            wallet.restoreState(state);
            accounts.restoreState(state);
            sellerProfile=readStrings(state.optJSONArray("sellerProfile"),sellerProfile);
            driverProfile=readStrings(state.optJSONArray("driverProfile"),driverProfile);
            orders.restoreState(state.getJSONArray("orders"));
            restoreInventory(state.optJSONArray("listings"));
            for(Line line:readLines(state.getJSONArray("cart"))) cart.add(cartLine(line,line.quantity));
        } catch (JSONException | IllegalArgumentException error) {
            Log.w("GrocerGo","Could not restore demo data",error);
            defaults();
        }
    }

    private static String[] readStrings(JSONArray json,String[] fallback) {
        if(json==null || json.length()<fallback.length) return fallback;
        String[] result=new String[fallback.length];
        for(int i=0;i<result.length;i++) result[i]=json.optString(i,fallback[i]);
        return result;
    }
    // đọc danh mục đã lưu và chuyển dữ liệu từ các bản cũ nếu cần
    private void restoreInventory(JSONArray inventory) throws JSONException {
        if(inventory==null || inventory.length()==0) return;
        if(inventory.getJSONObject(0).has("sellerId")) {
            listings.clear();
            for(int i=0;i<inventory.length();i++) {
                JSONObject item=inventory.getJSONObject(i);
                listings.add(new Listing(item.getInt("id"),item.getInt("productId"),item.getString("sellerId"),
                    item.optInt("areas",DemoOffers.BOTH),item.getString("name"),item.getInt("price"),
                    bounded(item.optInt("department"),Listing.DEPARTMENTS.length),item.getString("unit"),
                    item.optBoolean("stock",true)));
            }
            // thêm món mẫu mới và giữ giá, trạng thái tồn kho đã chỉnh
            for(Listing item:DemoOffers.catalogAdditions()) {
                boolean exists=listings.stream().anyMatch(entry -> entry.id==item.id
                    || (entry.shop.equals(item.shop) && entry.department==item.department
                        && entry.unit.equals(item.unit) && searchKey(entry.name).equals(searchKey(item.name))));
                if(!exists) listings.add(item);
            }
            return;
        }
        // giữ các chỉnh sửa trong danh mục cũ khi gắn món với gian hàng mẫu
        for(int i=0;i<inventory.length();i++) {
            JSONObject item=inventory.getJSONObject(i);
            int id=item.getInt("id");
            Listing seed=null;
            for(Listing listing:listings) if(listing.id==id && id<=6) { seed=listing; break; }
            int price=item.getInt("price");
            int department=bounded(item.optInt("department",seed==null?3:seed.department),Listing.DEPARTMENTS.length);
            String unit=item.optString("unit",seed==null?"kg":id==6?"kg":weight(product(id).grams));
            if(seed!=null) {
                if(unit.equals(weight(product(id).grams)) || (id==6 && unit.equals("kg"))) {
                    unit=seed.unit;
                    if(id!=6) price=price*1000/product(id).grams;
                }
                seed.name=item.getString("name");
                if(!seed.unit.equals(unit)) seed.productId=nextListingId();
                seed.unit=unit;
                seed.price=price;
                seed.department=department;
                seed.available=item.optBoolean("stock",true);
            } else {
                int next=nextListingId();
                listings.add(new Listing(next,next,"S01",DemoOffers.BOTH,item.getString("name"),price,department,unit,
                    item.optBoolean("stock",true)));
            }
        }
    }

    private int nextListingId() {
        int next=1;
        for(Listing listing:listings) next=Math.max(next,Math.max(listing.id,listing.productId)+1);
        return next;
    }
}
