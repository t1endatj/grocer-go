package com.example.grocergo.data;

import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import static com.example.grocergo.model.MarketData.*;

public final class DemoStore {
    private final SharedPreferences preferences;
    public final AdminStore admin;
    private final List<Line> cart = new ArrayList<>();
    private final List<Line> cartView = Collections.unmodifiableList(cart);
    public final List<Address> addresses = new ArrayList<>();
    public final List<Order> orders = new ArrayList<>();
    public final List<Listing> listings = new ArrayList<>();
    public final Set<Integer> favorites = new LinkedHashSet<>();
    public final Set<String> pinned = new LinkedHashSet<>();
    public String[] sellerProfile = {"Sạp Rau Cô Lan", "Chợ Thảo Điền", "08:30", "10:00"};
    public String[] driverProfile = {"Nguyễn Minh An", "59-AB 248.60", "Xe máy"};
    public String phone = "";
    public int address, slot, stock, payment;

    public DemoStore(SharedPreferences preferences) {
        this.preferences = preferences;
        admin = new AdminStore(preferences);
        defaults();
        restore();
    }

    private void defaults() {
        addresses.clear(); orders.clear(); listings.clear(); cart.clear(); favorites.clear(); pinned.clear();
        address = slot = stock = payment = 0;
        addresses.add(new Address("Nhà", "18 Đường số 12, Thảo Điền, TP.HCM", 24));
        addresses.add(new Address("Văn phòng", "42 Quốc Hương, Thảo Điền, TP.HCM", 32));
        orders.add(seedOrder(addresses.get(0)));
        for (Product product : CATALOG) {
            String prep = TextUtils.join(", ", Arrays.copyOfRange(product.preparation, 1, product.preparation.length));
            listings.add(new Listing(product.id, product.name, product.price, product.grams, prep, true));
        }
    }

    public Address address() { return addresses.get(address); }
    public List<Line> cartLines() { return cartView; }
    public Quote cartQuote() { return quote(cart, address(), admin.fees); }
    public boolean isAdmin() { return AdminStore.SAMPLE_PHONE.equals(phone); }
    public Order order(int number) {
        for (Order order : orders) if (order.number == number) return order;
        return orders.get(0);
    }
    public Listing listing(int id) {
        for (Listing listing : listings) if (listing.id == id) return listing;
        return null;
    }

    public boolean add(int id, int prep, int quantity) {
        boolean added = mergeCart(id, prep, quantity);
        if (added) save();
        return added;
    }

    public int addAll(List<Line> lines) {
        int added = 0;
        for (Line line : lines) {
            if (mergeCart(line.productId, line.prep, line.quantity)) added++;
        }
        if (added > 0) save();
        return added;
    }

    private boolean mergeCart(int id, int prep, int quantity) {
        for (Line line : cart) {
            if (line.productId == id && line.prep == prep) {
                int next = Math.min(Line.MAX_QUANTITY, line.quantity + quantity);
                if (next == line.quantity) return false;
                line.quantity = next;
                return true;
            }
        }
        cart.add(new Line(id, prep, quantity));
        return true;
    }

    public int cartRoom(int productId, int preparation) {
        for (Line line : cart) {
            if (line.productId == productId && line.prep == preparation) return Line.MAX_QUANTITY - line.quantity;
        }
        return Line.MAX_QUANTITY;
    }

    public boolean setCartQuantity(Line line, int quantity) {
        if (quantity < 1 || quantity > Line.MAX_QUANTITY || quantity == line.quantity || !cart.contains(line))
            return false;
        line.quantity = quantity;
        save();
        return true;
    }

    public boolean removeCartLine(Line line) {
        if (!cart.remove(line)) return false;
        save();
        return true;
    }

    public Order placeOrder() {
        Order order = new Order(orders.get(0).number + 1, cart, address(), slot, stock, payment, admin.fees);
        orders.add(0, order);
        cart.clear();
        save();
        return order;
    }

    public void save() {
        try {
            JSONObject state = new JSONObject();
            state.put("address", address).put("slot", slot).put("stock", stock).put("payment", payment).put("phone", phone);
            state.put("sellerProfile", new JSONArray(Arrays.asList(sellerProfile)));
            state.put("driverProfile", new JSONArray(Arrays.asList(driverProfile)));
            state.put("favorites", new JSONArray(favorites)).put("pinned", new JSONArray(pinned));
            state.put("cart", writeLines(cart));
            JSONArray addressList = new JSONArray();
            for (Address entry : addresses) addressList.put(writeAddress(entry));
            state.put("addresses", addressList);
            JSONArray orderList = new JSONArray();
            for (Order entry : orders) orderList.put(writeOrder(entry));
            state.put("orders", orderList);
            JSONArray inventory = new JSONArray();
            for (Listing entry : listings) inventory.put(new JSONObject().put("id", entry.id).put("name", entry.name)
                .put("price", entry.price).put("grams", entry.grams).put("prep", entry.prep).put("stock", entry.available));
            state.put("listings", inventory);
            preferences.edit().putString("java_demo_state", state.toString()).apply();
        } catch (JSONException error) { Log.w("GrocerGo", "Could not save demo data", error); }
    }

    private void restore() {
        String saved = preferences.getString("java_demo_state", "");
        if (saved.isEmpty()) return;
        try {
            JSONObject state = new JSONObject(saved);
            List<Address> savedAddresses = new ArrayList<>();
            JSONArray addressList = state.getJSONArray("addresses");
            for (int i = 0; i < addressList.length(); i++) savedAddresses.add(readAddress(addressList.getJSONObject(i)));
            if (!savedAddresses.isEmpty()) { addresses.clear(); addresses.addAll(savedAddresses); }
            address = bounded(state.optInt("address"), addresses.size());
            slot = bounded(state.optInt("slot"), SLOTS.length);
            stock = bounded(state.optInt("stock"), STOCK.length);
            payment = bounded(state.optInt("payment"), PAYMENT.length);
            phone = state.optString("phone");
            sellerProfile = readStrings(state.optJSONArray("sellerProfile"), sellerProfile);
            driverProfile = readStrings(state.optJSONArray("driverProfile"), driverProfile);
            JSONArray f = state.getJSONArray("favorites"), p = state.getJSONArray("pinned");
            for (int i = 0; i < f.length(); i++) favorites.add(f.getInt(i));
            for (int i = 0; i < p.length(); i++) pinned.add(p.getString(i));
            cart.addAll(readLines(state.getJSONArray("cart")));
            List<Order> savedOrders = new ArrayList<>();
            JSONArray history = state.getJSONArray("orders");
            for (int i = 0; i < history.length(); i++) savedOrders.add(readOrder(history.getJSONObject(i)));
            if (!savedOrders.isEmpty()) { orders.clear(); orders.addAll(savedOrders); }
            JSONArray inventory = state.getJSONArray("listings");
            listings.clear();
            for (int i = 0; i < inventory.length(); i++) {
                JSONObject item = inventory.getJSONObject(i);
                listings.add(new Listing(item.getInt("id"), item.getString("name"), item.getInt("price"),
                    item.getInt("grams"), item.optString("prep"), item.optBoolean("stock", true)));
            }
        } catch (JSONException | IllegalArgumentException error) {
            Log.w("GrocerGo", "Could not restore demo data", error);
            defaults();
        }
    }

    private static String[] readStrings(JSONArray json, String[] fallback) {
        if (json == null || json.length() != fallback.length) return fallback;
        String[] result = new String[fallback.length];
        for (int i = 0; i < result.length; i++) result[i] = json.optString(i, fallback[i]);
        return result;
    }
    private static int bounded(int index, int count) { return index >= 0 && index < count ? index : 0; }

    private static JSONObject writeAddress(Address a) throws JSONException {
        return new JSONObject().put("name", a.name).put("street", a.street).put("km", a.tenths);
    }
    private static Address readAddress(JSONObject a) throws JSONException {
        return new Address(a.getString("name"), a.getString("street"), a.getInt("km"));
    }
    private static JSONArray writeLines(List<Line> lines) throws JSONException {
        JSONArray list = new JSONArray();
        for (Line line : lines) list.put(new JSONArray().put(line.productId).put(line.prep).put(line.quantity));
        return list;
    }
    private static List<Line> readLines(JSONArray list) throws JSONException {
        List<Line> result = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONArray line = list.getJSONArray(i);
            result.add(new Line(line.getInt(0), line.getInt(1), line.getInt(2)));
        }
        return result;
    }
    private static JSONObject writeOrder(Order order) throws JSONException {
        JSONArray weights = new JSONArray(), proof = new JSONArray(), stops = new JSONArray(), ratings = new JSONArray();
        JSONArray shops = new JSONArray(), cancelled = new JSONArray();
        for (int weight : order.weights) weights.put(weight);
        for (boolean item : order.proofs) proof.put(item);
        for (int i = 0; i < order.lines.size(); i++) {
            shops.put(order.assignedShops[i]);
            cancelled.put(order.cancelledLines[i]);
        }
        for (Stop stop : order.stops) { stops.put(stop.state.ordinal()); ratings.put(stop.rating); }
        return new JSONObject().put("number", order.number).put("lines", writeLines(order.lines)).put("address", writeAddress(order.address))
            .put("feePolicy", AdminStore.writeFees(order.fees))
            .put("slot", order.slot).put("stock", order.stock).put("payment", order.payment).put("weights", weights)
            .put("assignedShops", shops).put("cancelledLines", cancelled)
            .put("proofs", proof).put("stops", stops).put("ratings", ratings).put("claimed", order.claimed).put("delivered", order.delivered)
            .put("incident", order.incident).put("reply", order.reply).put("complaint", order.complaint)
            .put("dispatchDriver", order.dispatchDriver).put("complaintStatus", order.complaintStatus.ordinal())
            .put("refundLine", order.refundLine).put("refundAmount", order.refundAmount).put("paidShops", new JSONArray(order.paidShops))
            .put("incidentPhoto", order.incidentPhoto).put("complaintPhoto", order.complaintPhoto).put("driverRating", order.driverRating);
    }
    private static Order readOrder(JSONObject entry) throws JSONException {
        Order order = new Order(entry.getInt("number"), readLines(entry.getJSONArray("lines")), readAddress(entry.getJSONObject("address")),
            bounded(entry.optInt("slot"), SLOTS.length), bounded(entry.optInt("stock"), STOCK.length),
            bounded(entry.optInt("payment"), PAYMENT.length), AdminStore.readFees(entry.optJSONObject("feePolicy")));
        JSONArray weights = entry.getJSONArray("weights"), proof = entry.getJSONArray("proofs"), stops = entry.getJSONArray("stops"), ratings = entry.getJSONArray("ratings");
        JSONArray shops = entry.optJSONArray("assignedShops"), cancelled = entry.optJSONArray("cancelledLines");
        for (int i = 0; i < order.weights.length; i++) {
            order.weights[i] = weights.optInt(i);
            order.proofs[i] = proof.optBoolean(i);
            if (shops != null) order.assignedShops[i] = shops.optString(i, order.assignedShops[i]);
            if (cancelled != null) order.cancelledLines[i] = cancelled.optBoolean(i);
        }
        order.rebuildStops();
        for (int i = 0; i < order.stops.size(); i++) {
            order.stops.get(i).state = StopState.values()[bounded(stops.optInt(i), StopState.values().length)];
            order.stops.get(i).rating = ratings.optInt(i);
        }
        order.claimed = entry.optBoolean("claimed");
        order.delivered = entry.optBoolean("delivered");
        order.incident = entry.optString("incident");
        order.reply = entry.optString("reply");
        order.complaint = entry.optString("complaint");
        order.dispatchDriver = entry.optString("dispatchDriver");
        order.complaintStatus = ComplaintStatus.values()[bounded(entry.optInt("complaintStatus"), ComplaintStatus.values().length)];
        order.refundLine = entry.optInt("refundLine", -1);
        order.refundAmount = entry.optInt("refundAmount");
        JSONArray paidShops = entry.optJSONArray("paidShops");
        if (paidShops != null) for (int i = 0; i < paidShops.length(); i++) order.paidShops.add(paidShops.getString(i));
        order.incidentPhoto = entry.optBoolean("incidentPhoto");
        order.complaintPhoto = entry.optBoolean("complaintPhoto");
        order.driverRating = entry.optInt("driverRating");
        applySavedStockReports(order, entry.optJSONArray("proposedShops"));
        return order;
    }

    private static void applySavedStockReports(Order order, JSONArray proposals) {
        if (proposals == null || order.claimed || order.delivered) return;
        for (int line = 0; line < order.lines.size(); line++) {
            if (proposals.isNull(line)) continue;
            for (int stop = 0; stop < order.stops.size(); stop++) {
                if (order.stops.get(stop).lines.contains(line)) {
                    order.reportStock(stop, line);
                    break;
                }
            }
        }
    }
}
