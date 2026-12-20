package com.example.grocergo.data;

import static com.example.grocergo.data.AdminStore.*;
import static com.example.grocergo.model.MarketData.*;

import com.example.grocergo.model.MarketData.*;
import java.util.*;

/** Advisory checks only: a matching image or unusual price never proves misconduct. */
final class OperationalAlerts {
  private OperationalAlerts() {}

  static void refresh(
      AdminStore admin,
      List<Listing> listings,
      List<Order> orders,
      Map<String, String> hashes,
      long now) {
    Map<String, Alert> previous = new LinkedHashMap<>();
    for (Alert alert : admin.alerts) previous.put(alert.id, alert);
    Map<String, Alert> detected = new LinkedHashMap<>();
    String day = SaleDay.date(0);
    int threshold = admin.highVariance ? 25 : admin.normalThreshold;
    for (Area area : admin.areas) {
      if (!area.active || area.center == null) continue;
      Map<String, List<Listing>> groups = new LinkedHashMap<>();
      for (Listing item : listings) {
        Partner seller = admin.partner(item.shop);
        if (seller == null
            || seller.driver
            || seller.status != PartnerStatus.APPROVED
            || !item.sellingToday()
            || item.todayPrice() <= 0) continue;
        int radius = isDryDepartment(item.department + 1) ? area.dryRadius : area.freshRadius;
        if (area.center.distanceTo(DemoOffers.shopPoint(seller)) > radius) continue;
        // Different packs, units and fish sizes are not comparable prices.
        String key =
            item.productId
                + "|"
                + item.unit
                + "|"
                + item.brand
                + "|"
                + item.packSize
                + "|"
                + item.fishMode
                + "|"
                + item.fishSize
                + "|"
                + item.fishGrams;
        groups.computeIfAbsent(key, k -> new ArrayList<>()).add(item);
      }
      for (List<Listing> group : groups.values()) {
        Set<String> sellers = new HashSet<>();
        for (Listing item : group) sellers.add(item.shop);
        if (sellers.size() < 2) continue;
        long total = 0;
        for (Listing item : group) total += item.todayPrice();
        long average = Math.round((double) total / group.size());
        for (Listing item : group) {
          int variance = (int) Math.round((item.todayPrice() - average) * 100.0 / average);
          if (item.todayPrice() <= average || variance < threshold) continue;
          String id =
              "PRICE:"
                  + day
                  + ":"
                  + area.name
                  + ":"
                  + item.id
                  + ":"
                  + item.todayPrice()
                  + ":"
                  + average;
          String detail =
              item.name
                  + ": "
                  + item.todayPrice()
                  + " đ/"
                  + item.unit
                  + ", trung bình "
                  + average
                  + " đ/"
                  + item.unit
                  + " tại "
                  + area.name
                  + ".";
          Alert alert =
              new Alert(
                  id, "Giá " + item.name + " cao", admin.partner(item.shop).name, detail, variance);
          alert.evidence =
              "So sánh "
                  + sellers.size()
                  + " sạp đang bán ngày "
                  + day
                  + ". Đây là dấu hiệu cần xem xét, không phải kết luận vi phạm.";
          detected.put(id, alert);
        }
      }
    }

    // Hashes are computed from uploaded bytes on the server. A new URL cannot hide reuse.
    Map<String, List<Proof>> proofs = new LinkedHashMap<>();
    for (Order order : orders) {
      for (int line = 0; line < order.lineCount(); line++) {
        for (String photo : order.scalePhotos(line)) {
          String hash = hashes.get(photo);
          if (hash == null || hash.isEmpty()) continue;
          proofs.computeIfAbsent(hash, k -> new ArrayList<>()).add(new Proof(order, line, photo));
        }
      }
    }
    for (Map.Entry<String, List<Proof>> entry : proofs.entrySet()) {
      List<Proof> uses = entry.getValue();
      Set<String> distinct = new LinkedHashSet<>();
      for (Proof proof : uses) distinct.add(proof.order.number() + ":" + proof.line);
      if (distinct.size() < 2) continue;
      String id = "PHOTO:" + entry.getKey() + ":" + String.join(",", distinct);
      StringBuilder evidence = new StringBuilder("Cùng nội dung ảnh xuất hiện tại: ");
      Set<String> shops = new LinkedHashSet<>();
      Alert alert =
          new Alert(
              id,
              "Trùng ảnh cân",
              "",
              "Ảnh giống hệt nhau được dùng cho nhiều dòng hàng. Cần đối chiếu trước khi kết luận.",
              -1);
      for (Proof proof : uses) {
        if (alert.photos.size() < 2) alert.photos.add(proof.photo);
        evidence
            .append(proof.order.code())
            .append(" / ")
            .append(proof.order.line(proof.line).product().name)
            .append("; ");
        String shop = proof.order.assignedShops[proof.line];
        if (shop != null && !shop.isEmpty()) shops.add(shop);
      }
      Alert named = new Alert(id, alert.title, String.join(", ", shops), alert.detail, -1);
      named.photos = alert.photos;
      named.evidence = evidence.toString();
      detected.put(id, named);
    }

    // Keep review notes and the original detection time when the same evidence reappears.
    List<Alert> result = new ArrayList<>();
    for (Alert alert : detected.values()) {
      Alert old = previous.get(alert.id);
      alert.createdAt = old == null ? now : old.createdAt;
      if (old != null) {
        alert.reviewed = old.reviewed;
        alert.reviewedAt = old.reviewedAt;
        alert.reviewNote = old.reviewNote;
      }
      result.add(alert);
    }
    for (Alert old : previous.values())
      if (old.reviewed && !detected.containsKey(old.id)) result.add(old);
    result.sort(Comparator.comparingLong((Alert alert) -> alert.createdAt).reversed());
    admin.alerts.clear();
    admin.alerts.addAll(result.subList(0, Math.min(200, result.size())));
  }

  private static final class Proof {
    final Order order;
    final int line;
    final String photo;

    Proof(Order order, int line, String photo) {
      this.order = order;
      this.line = line;
      this.photo = photo;
    }
  }
}
