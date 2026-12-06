package com.example.grocergo;

import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static com.example.grocergo.DemoOrderJson.*;
import static com.example.grocergo.MarketData.*;

public final class DemoStore {
    private final SharedPreferences preferences;
    final AdminStore admin;
    private final DemoAccounts accounts;
    private final DemoOrders orders;
    private final List<Line> cart = new ArrayList<>();
    private final List<Line> cartView = Collections.unmodifiableList(cart);
    private final List<Address> addresses = new ArrayList<>();
    private final List<Listing> listings = new ArrayList<>();
    private String[] sellerProfile = {"Sạp Rau Cô Lan", "Chợ Thảo Điền"};
    private String[] driverProfile = {"Nguyễn Minh An", "59-AB 248.60", "Xe máy"};
    int address, slot, stock, payment;

    DemoStore(SharedPreferences preferences) {
        this.preferences=preferences;
        admin=new AdminStore(preferences);
        accounts=new DemoAccounts(admin,this::save);
        orders=new DemoOrders(accounts,() -> driverProfile[0],this::save);
        defaults();
        restore();
    }

    private void defaults() {
        addresses.clear(); listings.clear(); cart.clear();
        accounts.reset();
        address=slot=stock=payment=0;
        addresses.add(new Address("Nhà","18 Đường số 12, Thảo Điền, TP.HCM",24));
        addresses.add(new Address("Văn phòng","42 Quốc Hương, Thảo Điền, TP.HCM",32));
        orders.reset(addresses.get(0));
        for (Product product : CATALOG) {
            listings.add(new Listing(product.id,product.name,product.price,product.department-1,
                legacyListingUnit(product.grams),true));
        }
    }

    public Address address() { return addresses.get(address); }
    public List<Address> deliveryAddresses() { return Collections.unmodifiableList(addresses); }
    public List<Line> cartLines() { return cartView; }
    public DemoOrders orders() { return orders; }
    public List<Listing> sellerListings() { return Collections.unmodifiableList(listings); }
    public Quote cartQuote() { return quote(cart,address(),admin.fees); }

    public int selectedAddress() { return address; }
    public int selectedSlot() { return slot; }
    public int selectedStockOption() { return stock; }
    public int selectedPayment() { return payment; }
    public String selectedPaymentLabel() { return PAYMENT[payment]; }

    public void selectAddress(int index) {
        address=index;
        for(int i=0;i<cart.size();i++) cart.set(i,cartLine(cart.get(i),cart.get(i).quantity));
        save();
    }
    public void selectSlot(int index) { slot=index; save(); }
    public void selectStockOption(int index) { stock=index; save(); }
    public void selectPayment(int index) { payment=index; save(); }

    public void saveDeliveryAddress(int index,String name,String street) {
        if(index<0) addresses.add(new Address(name,street,28));
        else addresses.set(index,new Address(name,street,addresses.get(index).tenths));
        save();
    }

    public DemoAccounts accounts() { return accounts; }
    public Listing listing(int id) {
        for (Listing listing : listings) if (listing.id==id) return listing;
        return null;
    }

    public int estimatedPrice(int productId) { return DemoOffers.estimatedPrice(productId,address()); }

    public boolean canPlaceOrder() {
        return !cart.isEmpty() && cart.stream().allMatch(line -> estimatedPrice(line.productId)>0);
    }

    public Line estimateLine(int id,int quantity) {
        int price=estimatedPrice(id);
        return new Line(id,0,quantity,"",price>0?price:product(id).price);
    }

    public Line cartLine(Line original,int quantity) {
        int price=estimatedPrice(original.productId);
        return new Line(original.productId,0,quantity,original.preparationNote(),price>0?price:original.unitPrice);
    }

    public void saveListing(Listing listing,String name,int price,int department,String unit) {
        if(listing==null) {
            int id=0;
            for(Listing entry:listings) id=Math.max(id,entry.id);
            listings.add(new Listing(id+1,name,price,department,unit,true));
        } else {
            listing.name=name;
            listing.price=price;
            listing.department=department;
            listing.unit=unit;
        }
        save();
    }

    public void setListingAvailability(Listing listing,boolean available) {
        listing.available=available;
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
        AdminStore.Partner partner=profilePartner(false);
        if(partner==null) {
            sellerProfile=values.clone();
            save();
        } else {
            savePartnerProfile(partner,values);
        }
    }

    public void saveDriverProfile(String[] values) {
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

    boolean add(int id, int quantity, String note) {
        boolean added=mergeCart(id,quantity,note.trim());
        if(added) save();
        return added;
    }

    public int addAll(List<Line> lines) {
        int added=0;
        for(Line line:lines) {
            if(mergeCart(line.productId,line.quantity,line.preparationNote())) added++;
        }
        if(added>0) save();
        return added;
    }

    private boolean mergeCart(int id, int quantity, String note) {
        int price=estimatedPrice(id);
        if(price==0) return false;
        int count=Math.min(quantity,cartRoom(id));
        if(count<=0) return false;
        for (Line line : cart) {
            if (line.productId==id && line.note.trim().equals(note)) {
                line.quantity+=count;
                return true;
            }
        }
        cart.add(new Line(id,0,count,note,price));
        return true;
    }

    public int cartRoom(int productId) {
        int room=Line.MAX_QUANTITY;
        for(Line line:cart) {
            if(line.productId==productId) room-=line.quantity;
        }
        return Math.max(0,room);
    }

    public boolean setCartQuantity(Line line,int quantity) {
        if(quantity<1 || quantity>line.quantity+cartRoom(line.productId)
                || quantity==line.quantity || !cart.contains(line)) return false;
        line.quantity=quantity;
        save();
        return true;
    }

    public void setCartNote(Line line,String note) {
        if(line.note.equals(note) || !cart.contains(line)) return;
        line.note=note;
        save();
    }

    public boolean removeCartLine(Line line) {
        if(!cart.remove(line)) return false;
        save();
        return true;
    }

    Order placeOrder() {
        Order order=orders.create(cart,address(),slot,stock,payment,admin.fees);
        cart.clear();
        save();
        return order;
    }

    void save() {
        try {
            JSONObject state=new JSONObject();
            state.put("address",address).put("slot",slot).put("stock",stock).put("payment",payment);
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
                .put("price",entry.price).put("department",entry.department).put("unit",entry.unit).put("stock",entry.available));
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
            for(int i=0;i<addressList.length();i++) savedAddresses.add(readAddress(addressList.getJSONObject(i)));
            if (!savedAddresses.isEmpty()) { addresses.clear(); addresses.addAll(savedAddresses); }
            address=bounded(state.optInt("address"),addresses.size());
            slot=bounded(state.optInt("slot"),SLOTS.length);
            stock=bounded(state.optInt("stock"),STOCK.length);
            payment=bounded(state.optInt("payment"),PAYMENT.length);
            accounts.restoreState(state);
            sellerProfile=readStrings(state.optJSONArray("sellerProfile"),sellerProfile);
            driverProfile=readStrings(state.optJSONArray("driverProfile"),driverProfile);
            // Convert old cart options into notes, while keeping old orders and their prices intact.
            for(Line line:readLines(state.getJSONArray("cart"))) cart.add(cartLine(line,line.quantity));
            orders.restoreState(state.getJSONArray("orders"));
            JSONArray inventory=state.getJSONArray("listings");
            listings.clear();
            for(int i=0;i<inventory.length();i++) {
                JSONObject item=inventory.getJSONObject(i);
                int id=item.getInt("id");
                int department=bounded(item.optInt("department",legacyListingDepartment(id)),Listing.DEPARTMENTS.length);
                String unit=item.optString("unit",legacyListingUnit(item.optInt("grams",1000)));
                listings.add(new Listing(id,item.getString("name"),item.getInt("price"),department,unit,item.optBoolean("stock",true)));
            }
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
    private static int legacyListingDepartment(int id) {
        for(Product product:CATALOG) if(product.id==id) return product.department-1;
        return Listing.DEPARTMENTS.length-1;
    }

    private static String legacyListingUnit(int grams) { return grams==1000?"kg":weight(grams); }
}
