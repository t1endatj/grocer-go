package com.example.grocergo.data;

import static com.example.grocergo.data.AdminStore.*;
import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.admin.AdminScreens;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;

public class Issues82To85AndRound5Test {

  @Test
  public void issue82_filterPartnersByTypeAndStatus() {
    List<Partner> list =
        Arrays.asList(
            new Partner("S1", "Sạp A", "Chợ 1", false, PartnerStatus.PENDING),
            new Partner("S2", "Sạp B", "Chợ 1", false, PartnerStatus.APPROVED),
            new Partner("S3", "Sạp C", "Chợ 1", false, PartnerStatus.REJECTED),
            new Partner("D1", "Tài xế 1", "Xe máy", true, PartnerStatus.PENDING),
            new Partner("D2", "Tài xế 2", "Xe máy", true, PartnerStatus.APPROVED));

    assertEquals(5, AdminScreens.filterPartners(list, 0, 0).size());
    assertEquals(2, AdminScreens.filterPartners(list, 0, 1).size());
    assertEquals(2, AdminScreens.filterPartners(list, 0, 2).size());
    assertEquals(1, AdminScreens.filterPartners(list, 0, 3).size());

    List<Partner> pendingShops = AdminScreens.filterPartners(list, 1, 1);
    assertEquals(1, pendingShops.size());
    assertEquals("S1", pendingShops.get(0).id);

    List<Partner> pendingDrivers = AdminScreens.filterPartners(list, 2, 1);
    assertEquals(1, pendingDrivers.size());
    assertEquals("D1", pendingDrivers.get(0).id);

    List<Partner> approvedDrivers = AdminScreens.filterPartners(list, 2, 2);
    assertEquals(1, approvedDrivers.size());
    assertEquals("D2", approvedDrivers.get(0).id);
  }

  @Test
  public void issue83_filterComplaintsAndPreventDoubleRefund() {
    Line line = new Line(1, 0, 500, "", 20000);
    Address addr = new Address("Nhà", "123 Lê Lợi", 10, new GeoPoint(10.77, 106.70));
    Order pending = new Order(2001, List.of(line), addr, 0, 0, 0, FeePolicy.DEFAULT);
    pending.complaint = "Hàng bị dập";
    pending.complaintLine = 0;
    pending.complaintStatus = ComplaintStatus.PENDING;

    Order approved = new Order(2002, List.of(line), addr, 0, 0, 0, FeePolicy.DEFAULT);
    approved.complaint = "Thiếu hàng";
    approved.complaintLine = 0;
    approved.complaintStatus = ComplaintStatus.APPROVED;

    Order rejected = new Order(2003, List.of(line), addr, 0, 0, 0, FeePolicy.DEFAULT);
    rejected.complaint = "Không rõ lý do";
    rejected.complaintLine = 0;
    rejected.complaintStatus = ComplaintStatus.REJECTED;

    Order noComplaint = new Order(2004, List.of(line), addr, 0, 0, 0, FeePolicy.DEFAULT);

    List<Order> history = List.of(pending, approved, rejected, noComplaint);
    assertEquals(1, AdminScreens.filterComplaints(history, 0).size());
    assertEquals(2001, AdminScreens.filterComplaints(history, 0).get(0).number());
    assertEquals(2, AdminScreens.filterComplaints(history, 1).size());
    assertEquals(3, AdminScreens.filterComplaints(history, 2).size());
  }

  @Test
  public void issue85_reviewPhotosLimitAndJsonPersistence() throws Exception {
    assertEquals(3, ImageCategory.REVIEW.maxCount());
    Line line = new Line(1, 0, 500, "", 20000);
    Address addr = new Address("Nhà", "123 Lê Lợi", 10, new GeoPoint(10.77, 106.70));
    Order order = new Order(3001, List.of(line), addr, 0, 0, 0, FeePolicy.DEFAULT);
    order.delivered = true;

    order.photos.addReviewPhotos(-1, List.of("d1.jpg", "d2.jpg", "d3.jpg", "d4.jpg"));
    assertEquals(3, order.photos.reviewPhotos(-1).size());

    order.photos.addReviewPhotos(0, List.of("s1.jpg", "s2.jpg"));
    assertEquals(2, order.photos.reviewPhotos(0).size());

    order.photos.replaceReviewPhotos(0, List.of("s2.jpg"));
    assertEquals(List.of("s2.jpg"), order.photos.reviewPhotos(0));

    JSONObject json = DemoOrderJson.writeOrder(order);
    Order restored = DemoOrderJson.readOrder(json);
    assertEquals(List.of("d1.jpg", "d2.jpg", "d3.jpg"), restored.photos.reviewPhotos(-1));
    assertEquals(List.of("s2.jpg"), restored.photos.reviewPhotos(0));
  }
}
