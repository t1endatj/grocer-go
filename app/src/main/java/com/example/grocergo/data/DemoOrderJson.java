package com.example.grocergo.data;

import static com.example.grocergo.model.MarketData.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// chuyển địa chỉ, dòng giỏ và đơn mẫu giữa đối tượng Java và dữ liệu JSON
public final class DemoOrderJson {
  private DemoOrderJson() {}

  static int bounded(int index, int count) {
    return index >= 0 && index < count ? index : 0;
  }

  static JSONObject writeAddress(Address a) throws JSONException {
    JSONObject saved =
        new JSONObject().put("name", a.name).put("street", a.street).put("km", a.tenths);
    if (a.point != null) saved.put("lat", a.point.lat).put("lon", a.point.lon);
    return saved;
  }

  static Address readAddress(JSONObject a) throws JSONException {
    GeoPoint point =
        a.has("lat") && a.has("lon") ? new GeoPoint(a.getDouble("lat"), a.getDouble("lon")) : null;
    return new Address(a.getString("name"), a.getString("street"), a.getInt("km"), point);
  }

  // lưu cả thông tin món và đơn giá để đơn cũ đọc lại đúng số tiền
  static JSONArray writeLines(List<Line> lines) throws JSONException {
    JSONArray list = new JSONArray();
    for (Line line : lines) {
      Product item = line.product();
      JSONObject snapshot =
          new JSONObject()
              .put("name", item.name)
              .put("unit", item.unit)
              .put("department", item.department)
              .put("basis", item.grams)
              .put("shop", item.shop)
              .put("brand", item.brand)
              .put("packSize", item.packSize)
              .put("photo", item.photo)
              .put("infoSource", item.infoSource)
              .put("photoSource", item.photoSource)
              .put("photoCredit", item.photoCredit)
              .put("fishFamily", item.fishFamily)
              .put("fishMode", item.fishMode)
              .put("fishSize", item.fishSize)
              .put("fishGrams", item.fishGrams)
              .put("sourceId", item.sourceId);
      list.put(
          new JSONArray()
              .put(line.productId)
              .put(line.prep)
              .put(line.quantity)
              .put(line.note)
              .put(line.unitPrice)
              .put(snapshot)
              .put(line.selected));
    }
    return list;
  }

  // đọc cả dòng có khối lượng linh hoạt và dòng lưu theo số phần của bản cũ
  static List<Line> readLines(JSONArray list) throws JSONException {
    List<Line> result = new ArrayList<>();
    for (int i = 0; i < list.length(); i++) {
      JSONArray line = list.getJSONArray(i);
      int id = line.getInt(0);
      JSONObject snapshot = line.optJSONObject(5);
      int price = line.length() > 4 ? line.getInt(4) : product(id).price;
      int amount = line.getInt(2);
      int prep = line.getInt(1);
      String note = line.optString(3, "");
      Line restored =
          snapshot == null
              ? new Line(id, prep, amount, note, price)
              : new Line(readProduct(id, price, snapshot), prep, amount, note, price);
      restored.selected = line.optBoolean(6, true);
      result.add(restored);
    }
    return result;
  }

  private static Product readProduct(int id, int price, JSONObject saved) throws JSONException {
    int department = saved.getInt("department");
    Product template =
        DemoOffers.template(
            saved.optInt("sourceId", id) > 0 ? saved.optInt("sourceId", id) : id, department - 1);
    Product result =
        new Product(
            id,
            saved.getString("name"),
            department,
            template.image,
            price,
            saved.getInt("basis"),
            saved.getString("unit"),
            saved.getString("shop"),
            template.origin,
            template.storage,
            template.description,
            template.preparation,
            template.fee);
    result.brand = saved.optString("brand");
    result.packSize = saved.optString("packSize");
    result.photo = saved.optString("photo");
    result.infoSource = saved.optString("infoSource");
    result.photoSource = saved.optString("photoSource");
    result.photoCredit = saved.optString("photoCredit");
    result.fishFamily = saved.optString("fishFamily");
    result.fishMode = saved.optString("fishMode");
    result.fishSize = saved.optString("fishSize");
    result.fishGrams = saved.optInt("fishGrams");
    result.sourceId = saved.optInt("sourceId");
    return result;
  }

  public static JSONObject writeOrder(Order order) throws JSONException {
    JSONArray weights = new JSONArray(),
        prices = new JSONArray(),
        proof = new JSONArray(),
        stops = new JSONArray(),
        ratings = new JSONArray();
    JSONArray shops = new JSONArray(),
        cancelled = new JSONArray(),
        reviews = new JSONArray(),
        scalePhotos = new JSONArray();
    JSONArray scalePhotoGroups = new JSONArray();
    for (int weight : order.weights) weights.put(weight);
    for (int price : order.actualPrices) prices.put(price);
    for (int i = 0; i < order.lines.size(); i++) {
      proof.put(order.hasScalePhoto(i));
      scalePhotos.put(order.scalePhoto(i));
      scalePhotoGroups.put(writeStringArray(order.scalePhotos(i)));
      shops.put(order.assignedShops[i]);
      cancelled.put(order.cancelledLines[i]);
    }
    for (Stop stop : order.stops) {
      stops.put(stop.state.ordinal());
      ratings.put(stop.rating);
      reviews.put(stop.review);
    }
    JSONObject points = new JSONObject();
    for (Map.Entry<String, GeoPoint> point : order.shopPoints.entrySet())
      points.put(
          point.getKey(), new JSONArray().put(point.getValue().lat).put(point.getValue().lon));
    JSONArray replacementPrices = new JSONArray();
    for (int price : order.replacementPrices) replacementPrices.put(price);
    JSONArray lineCancelledAt = new JSONArray();
    for (long ts : order.lineCancelledAt) lineCancelledAt.put(ts);
    JSONArray shopReviewPhotos = new JSONArray();
    for (int i = 0; i < order.stops.size(); i++) {
      shopReviewPhotos.put(writeStringArray(order.photos.reviewPhotos(i)));
    }
    return new JSONObject()
        .put("number", order.number)
        .put("lines", writeLines(order.lines))
        .put("address", writeAddress(order.address))
        .put("feePolicy", AdminStore.writeFees(order.fees))
        .put("slot", order.slot)
        .put("stock", order.stock)
        .put("payment", order.payment)
        .put("weights", weights)
        .put("actualPrices", prices)
        .put("replacementPrices", replacementPrices)
        .put("shopPoints", points)
        .put("lockedPrices", order.lockedPrices)
        .put("assignedShops", shops)
        .put("cancelledLines", cancelled)
        .put("lineCancelledAt", lineCancelledAt)
        .put("proofs", proof)
        .put("scalePhotos", scalePhotos)
        .put("scalePhotoGroups", scalePhotoGroups)
        .put("stops", stops)
        .put("ratings", ratings)
        .put("claimed", order.claimed)
        .put("delivered", order.delivered)
        .put("dispatchStarted", order.dispatchStarted)
        .put("dispatchAt", order.dispatchAt)
        .put("customerCancelled", order.customerCancelled)
        .put("adminCancelled", order.adminCancelled)
        .put("scheduledWindow", order.scheduledWindow)
        .put("walletCharged", order.walletCharged)
        .put("deliveryDeadline", order.deliveryDeadline)
        .put("deliveredAt", order.deliveredAt)
        .put("dispatchedAt", order.dispatchedAt)
        .put("preparingAt", order.preparingAt)
        .put("readyAt", order.readyAt)
        .put("deliveringAt", order.deliveringAt)
        .put("placedAt", order.placedAt)
        .put("cancelledAt", order.cancelledAt)
        .put("refundAt", order.refundAt)
        .put("customerPhone", order.customerPhone)
        .put("deliveryPhoto", order.deliveryPhoto())
        .put("handoverPhotos", writeStringArray(order.handoverPhotos()))
        .put("complaint", order.complaint)
        .put("dispatchDriver", order.dispatchDriver)
        .put("dispatchDriverId", order.dispatchDriverId)
        .put("complaintStatus", order.complaintStatus.ordinal())
        .put("refundLine", order.refundLine)
        .put("refundAmount", order.refundAmount)
        .put("paidShops", new JSONArray(order.paidShops))
        .put("complaintPhoto", order.hasComplaintPhoto())
        .put("complaintPhotos", writeStringArray(order.complaintPhotos()))
        .put("complaintLine", order.complaintLine)
        .put("complainantPhone", order.complainantPhone)
        .put("refundSettled", order.refundSettled)
        .put("driverRating", order.driverRating)
        .put("driverReview", order.driverReview)
        .put("driverReviewPhotos", writeStringArray(order.photos.reviewPhotos(-1)))
        .put("shopReviewPhotos", shopReviewPhotos)
        .put("shopReviews", reviews);
  }

  public static Order readOrder(JSONObject entry) throws JSONException {
    Order order =
        new Order(
            entry.getInt("number"),
            readLines(entry.getJSONArray("lines")),
            readAddress(entry.getJSONObject("address")),
            bounded(entry.optInt("slot"), SLOTS.length),
            bounded(entry.optInt("stock"), STOCK.length),
            bounded(entry.optInt("payment"), PAYMENT.length),
            AdminStore.readFees(entry.optJSONObject("feePolicy")));
    JSONArray weights = entry.getJSONArray("weights"),
        proof = entry.optJSONArray("proofs"),
        stops = entry.getJSONArray("stops"),
        ratings = entry.getJSONArray("ratings");
    JSONArray prices = entry.optJSONArray("actualPrices");
    JSONArray replacements = entry.optJSONArray("replacementPrices");
    JSONArray shops = entry.optJSONArray("assignedShops"),
        cancelled = entry.optJSONArray("cancelledLines"),
        lineCancelledAt = entry.optJSONArray("lineCancelledAt");
    JSONArray reviews = entry.optJSONArray("shopReviews");
    JSONArray scalePhotos = entry.optJSONArray("scalePhotos");
    JSONArray scalePhotoGroups = entry.optJSONArray("scalePhotoGroups");
    for (int i = 0; i < order.weights.length; i++) {
      order.weights[i] = weights.optInt(i);
      if (prices != null) order.actualPrices[i] = Math.max(0, prices.optInt(i));
      if (replacements != null) order.replacementPrices[i] = Math.max(0, replacements.optInt(i));
      // Ưu tiên danh sách ảnh cân mới theo từng lineIndex, dự phòng đọc trường chuỗi cũ
      List<String> linePhotos =
          scalePhotoGroups != null
              ? readStringArray(scalePhotoGroups.optJSONArray(i))
              : new ArrayList<>();
      if (linePhotos.isEmpty() && scalePhotos != null) {
        String legacySingle = scalePhotos.optString(i, "");
        if (!legacySingle.isEmpty()) linePhotos.add(legacySingle);
      }
      if (!linePhotos.isEmpty()) {
        order.photos.replaceScalePhotos(i, linePhotos);
      } else if (proof != null && proof.optBoolean(i)) {
        // Chỉ giữ cờ tương thích cũ, không tạo đường dẫn ảnh giả
        order.photos.setLegacyScaleProof(i, true);
      }
      if (shops != null) order.assignedShops[i] = shops.optString(i, order.assignedShops[i]);
      if (cancelled != null) order.cancelledLines[i] = cancelled.optBoolean(i);
      if (lineCancelledAt != null) order.lineCancelledAt[i] = Math.max(0L, lineCancelledAt.optLong(i));
    }
    JSONObject savedPoints = entry.optJSONObject("shopPoints");
    if (savedPoints != null) {
      Iterator<String> shopsAtPoints = savedPoints.keys();
      while (shopsAtPoints.hasNext()) {
        String shop = shopsAtPoints.next();
        JSONArray point = savedPoints.getJSONArray(shop);
        order.shopPoints.put(shop, new GeoPoint(point.getDouble(0), point.getDouble(1)));
      }
    }
    order.lockedPrices = entry.optBoolean("lockedPrices");
    order.rebuildStops();
    for (int i = 0; i < order.stops.size(); i++) {
      Stop stop = order.stops.get(i);
      if (stop.isCancelled()) continue;
      if (i < stops.length()) {
        StopState savedState =
            StopState.values()[bounded(stops.optInt(i), StopState.values().length)];
        if (savedState != StopState.CANCELLED) stop.state = savedState;
      }
      if (ratings != null && i < ratings.length()) stop.rating = ratings.optInt(i);
      if (reviews != null && i < reviews.length()) stop.review = reviews.optString(i, "");
    }
    order.claimed = entry.optBoolean("claimed");
    order.delivered = entry.optBoolean("delivered");
    order.dispatchStarted = entry.optBoolean("dispatchStarted");
    order.dispatchAt = entry.optLong("dispatchAt");
    order.placedAt =
        entry.optLong("placedAt", Math.max(0, order.dispatchAt - DemoStore.DISPATCH_DELAY_MS));
    order.cancelledAt = entry.optLong("cancelledAt");
    order.refundAt = entry.optLong("refundAt");
    order.customerCancelled = entry.optBoolean("customerCancelled");
    order.adminCancelled = entry.optBoolean("adminCancelled");
    order.scheduledWindow = entry.optString("scheduledWindow");
    order.deliveryDeadline = entry.optLong("deliveryDeadline");
    if (!entry.has("deliveryDeadline") && !order.delivered)
      order.deliveryDeadline =
          DeliveryWindows.legacyDeadline(order.scheduledWindow, System.currentTimeMillis());
    order.deliveredAt = entry.optLong("deliveredAt");
    order.dispatchedAt = entry.optLong("dispatchedAt");
    order.preparingAt = entry.optLong("preparingAt");
    order.readyAt = entry.optLong("readyAt");
    order.deliveringAt = entry.optLong("deliveringAt");
    order.walletCharged = entry.optBoolean("walletCharged");
    order.customerPhone = entry.optString("customerPhone");
    List<String> handoverPhotos = readStringArray(entry.optJSONArray("handoverPhotos"));
    if (handoverPhotos.isEmpty()) {
      String legacyDelivery = entry.optString("deliveryPhoto", "");
      if (!legacyDelivery.isEmpty()) handoverPhotos.add(legacyDelivery);
    }
    if (!handoverPhotos.isEmpty()) order.photos.replaceHandoverPhotos(handoverPhotos);
    order.complaint = entry.optString("complaint");
    order.dispatchDriver = entry.optString("dispatchDriver");
    order.dispatchDriverId = entry.optString("dispatchDriverId");
    order.complaintStatus =
        ComplaintStatus.values()[
            bounded(entry.optInt("complaintStatus"), ComplaintStatus.values().length)];
    order.refundLine = entry.optInt("refundLine", -1);
    order.refundAmount = entry.optInt("refundAmount");
    JSONArray paidShops = entry.optJSONArray("paidShops");
    if (paidShops != null)
      for (int i = 0; i < paidShops.length(); i++) order.paidShops.add(paidShops.getString(i));
    boolean legacyRefundSettled =
        order.refundLine >= 0
            && order.refundLine < order.lineCount()
            && order.paidShops.contains(order.assignedShop(order.refundLine));
    order.refundSettled = entry.optBoolean("refundSettled", legacyRefundSettled);
    List<String> complaintPhotos = readStringArray(entry.optJSONArray("complaintPhotos"));
    if (complaintPhotos.isEmpty()) {
      Object complaintPhoto = entry.opt("complaintPhoto");
      if (complaintPhoto instanceof String && !((String) complaintPhoto).trim().isEmpty()) {
        complaintPhotos.add(((String) complaintPhoto).trim());
      } else if (entry.optBoolean("complaintPhoto")) {
        // Không chuyển boolean cũ thành đường dẫn giả; chỉ giữ cờ tương thích chỉ đọc
        order.photos.setLegacyComplaintFlag(true);
      }
    }
    if (!complaintPhotos.isEmpty()) order.photos.replaceComplaintPhotos(complaintPhotos);
    order.complaintLine = entry.optInt("complaintLine", -1);
    order.complainantPhone = entry.optString("complainantPhone");
    order.driverRating = entry.optInt("driverRating");
    order.driverReview = entry.optString("driverReview");
    List<String> driverReviewPhotos = readStringArray(entry.optJSONArray("driverReviewPhotos"));
    if (!driverReviewPhotos.isEmpty()) order.photos.replaceReviewPhotos(-1, driverReviewPhotos);
    JSONArray shopReviewPhotos = entry.optJSONArray("shopReviewPhotos");
    if (shopReviewPhotos != null) {
      for (int i = 0; i < shopReviewPhotos.length(); i++) {
        List<String> list = readStringArray(shopReviewPhotos.optJSONArray(i));
        if (!list.isEmpty()) order.photos.replaceReviewPhotos(i, list);
      }
    }
    applySavedStockReports(order, entry.optJSONArray("proposedShops"));
    return order;
  }

  private static JSONArray writeStringArray(List<String> values) {
    JSONArray array = new JSONArray();
    for (String value : values) if (value != null && !value.isEmpty()) array.put(value);
    return array;
  }

  private static List<String> readStringArray(JSONArray array) {
    List<String> values = new ArrayList<>();
    if (array == null) return values;
    for (int i = 0; i < array.length(); i++) {
      String value = array.optString(i, "").trim();
      if (!value.isEmpty()) values.add(value);
    }
    return values;
  }

  // áp dụng lại báo hết hàng từ định dạng đơn cũ khi mở dữ liệu đã lưu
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
