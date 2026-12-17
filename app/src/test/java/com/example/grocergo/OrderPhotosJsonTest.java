package com.example.grocergo;

import com.example.grocergo.data.DemoOrderJson;
import com.example.grocergo.service.ImageCategory;
import com.example.grocergo.ui.common.OrderPhotos;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static com.example.grocergo.model.MarketData.*;
import static org.junit.Assert.*;

/**
 * Kiểm thử đơn vị cho mô hình {@link OrderPhotos} (3 nhóm ảnh, tách theo lineIndex)
 * và khả năng đọc/ghi JSON tương thích ngược 2 chiều của {@link DemoOrderJson}.
 */
public class OrderPhotosJsonTest {

    @Test
    public void orderPhotos_keepsScalePhotosIsolatedByLineIndexAndEnforcesLimits() {
        OrderPhotos photos = new OrderPhotos(2);

        photos.addScalePhotos(0, Arrays.asList("/app/scale_0a.jpg", "/app/scale_0b.jpg", "/app/scale_0c.jpg", "/app/scale_0d.jpg"));
        photos.addScalePhotos(1, Collections.singletonList("/app/scale_1a.jpg"));

        assertEquals(Arrays.asList("/app/scale_0a.jpg", "/app/scale_0b.jpg", "/app/scale_0c.jpg"), photos.scalePhotos(0));
        assertEquals(Collections.singletonList("/app/scale_1a.jpg"), photos.scalePhotos(1));

        // Xóa ảnh cân của dòng 0 không được ảnh hưởng tới dòng 1
        List<String> cleared = photos.clearScalePhotos(0);
        assertEquals(3, cleared.size());
        assertTrue(photos.scalePhotos(0).isEmpty());
        assertFalse(photos.hasScalePhoto(0));
        assertEquals(Collections.singletonList("/app/scale_1a.jpg"), photos.scalePhotos(1));
        assertTrue(photos.hasScalePhoto(1));

        // Kiểm tra giới hạn ảnh bàn giao (tối đa 3) và khiếu nại (tối đa 5)
        photos.addHandoverPhotos(Arrays.asList("/h1.jpg", "/h2.jpg", "/h3.jpg", "/h4.jpg"));
        assertEquals(3, photos.handoverPhotos().size());

        photos.addComplaintPhotos(Arrays.asList("/c1.jpg", "/c2.jpg", "/c3.jpg", "/c4.jpg", "/c5.jpg", "/c6.jpg"));
        assertEquals(5, photos.complaintPhotos().size());

        assertEquals(0, photos.remainingSlots(ImageCategory.HANDOVER, -1, false));
        assertEquals(ImageCategory.HANDOVER.maxCount(), photos.remainingSlots(ImageCategory.HANDOVER, -1, true));

        photos.addReviewPhotos(Arrays.asList("/r1.jpg", "/r2.jpg", "/r3.jpg", "/r4.jpg"));
        assertEquals(3, photos.reviewPhotos().size());
        assertTrue(photos.hasReviewPhoto());
    }

    @Test
    public void demoOrderJson_readsLegacyFormatWithoutCreatingFakeComplaintOrScalePaths() throws Exception {
        Address address = new Address("Nhà", "12 Thảo Điền", 25, THAO_DIEN);
        Order sample = new Order(1050, Arrays.asList(new Line(1, 0, 1), new Line(3, 0, 1)), address, 0, 0, 0, FeePolicy.DEFAULT);
        JSONObject legacyJson = DemoOrderJson.writeOrder(sample);

        // Giả lập JSON phiên bản cũ: xóa toàn bộ key mới và đặt dữ liệu cũ
        legacyJson.remove("scalePhotoGroups");
        legacyJson.remove("handoverPhotos");
        legacyJson.remove("complaintPhotos");
        legacyJson.put("scalePhotos", new JSONArray().put("/legacy/scale_line0.jpg").put(""));
        legacyJson.put("proofs", new JSONArray().put(true).put(true));
        legacyJson.put("deliveryPhoto", "/legacy/delivery.jpg");
        legacyJson.put("complaint", "Thiếu món · Thiếu 1 phần rau");
        legacyJson.put("complaintPhoto", true);

        Order restored = DemoOrderJson.readOrder(legacyJson);

        // Dòng 0 đọc được đường dẫn cũ
        assertEquals(Collections.singletonList("/legacy/scale_line0.jpg"), restored.scalePhotos(0));
        assertEquals("/legacy/scale_line0.jpg", restored.scalePhoto(0));
        assertTrue(restored.hasScalePhoto(0));

        // Dòng 1 chỉ có proofs=true cũ -> KHÔNG tạo đường dẫn giả
        assertTrue(restored.scalePhotos(1).isEmpty());
        assertEquals("", restored.scalePhoto(1));
        assertTrue(restored.hasScalePhoto(1));
        assertTrue(restored.photos().hasLegacyScaleFlagOnly(1));

        // Ảnh bàn giao cũ được ánh xạ sang handoverPhotos
        assertEquals(Collections.singletonList("/legacy/delivery.jpg"), restored.handoverPhotos());
        assertEquals("/legacy/delivery.jpg", restored.deliveryPhoto());
        assertTrue(restored.hasDeliveryPhoto());

        // complaintPhoto=true cũ -> KHÔNG tự động tạo đường dẫn ảnh giả
        assertTrue("Không được tạo đường dẫn giả cho complaintPhoto boolean cũ", restored.complaintPhotos().isEmpty());
        assertTrue(restored.hasComplaintPhoto());
        assertTrue(restored.photos().hasLegacyComplaintFlagOnly());
    }

    @Test
    public void demoOrderJson_roundTripsAllThreeMultiPhotoGroupsAndLegacyFields() throws Exception {
        Address address = new Address("Nhà", "12 Thảo Điền", 25, THAO_DIEN);
        Order order = new Order(1099, Arrays.asList(new Line(1, 0, 1), new Line(4, 2, 1)), address, 0, 0, 0, FeePolicy.DEFAULT);
        order.photos().replaceScalePhotos(0, Arrays.asList("/local/scale/l0_1.jpg", "/local/scale/l0_2.jpg"));
        order.photos().replaceScalePhotos(1, Collections.singletonList("/local/scale/l1_1.jpg"));
        order.photos().replaceHandoverPhotos(Arrays.asList("/local/handover/h1.jpg", "/local/handover/h2.jpg"));
        order.photos().replaceComplaintPhotos(Arrays.asList("/local/complaint/c1.jpg", "/local/complaint/c2.jpg", "/local/complaint/c3.jpg"));
        order.photos().replaceReviewPhotos(Arrays.asList("/local/review/r1.jpg", "/local/review/r2.jpg"));

        JSONObject json = DemoOrderJson.writeOrder(order);

        // Xác nhận khóa cũ vẫn đồng bộ để tương thích 2 chiều
        assertEquals("/local/scale/l0_1.jpg", json.getJSONArray("scalePhotos").getString(0));
        assertEquals("/local/handover/h1.jpg", json.getString("deliveryPhoto"));
        assertTrue(json.getBoolean("complaintPhoto"));

        Order restored = DemoOrderJson.readOrder(json);
        assertEquals(Arrays.asList("/local/scale/l0_1.jpg", "/local/scale/l0_2.jpg"), restored.scalePhotos(0));
        assertEquals(Collections.singletonList("/local/scale/l1_1.jpg"), restored.scalePhotos(1));
        assertEquals(Arrays.asList("/local/handover/h1.jpg", "/local/handover/h2.jpg"), restored.handoverPhotos());
        assertEquals(Arrays.asList("/local/complaint/c1.jpg", "/local/complaint/c2.jpg", "/local/complaint/c3.jpg"),
            restored.complaintPhotos());
        assertEquals(Arrays.asList("/local/review/r1.jpg", "/local/review/r2.jpg"), restored.reviewPhotos());
        assertFalse(restored.photos().hasLegacyComplaintFlagOnly());
    }

    @Test
    public void reportStock_clearsOnlyAffectedLineScalePhotos() {
        Address address = new Address("Nhà", "12 Thảo Điền", 25, THAO_DIEN);
        // Hai dòng cùng một sạp (Sạp Rau Cô Lan: product 1 và product 2)
        Order order = new Order(1100, Arrays.asList(new Line(1, 0, 1), new Line(2, 0, 1)), address, 0, 1, 0, FeePolicy.DEFAULT);
        order.photos().replaceScalePhotos(0, Arrays.asList("/local/scale/line0_a.jpg", "/local/scale/line0_b.jpg"));
        order.photos().replaceScalePhotos(1, Collections.singletonList("/local/scale/line1_a.jpg"));

        List<String> cleared = order.reportStock(0, 0, "");
        assertEquals(Arrays.asList("/local/scale/line0_a.jpg", "/local/scale/line0_b.jpg"), cleared);
        assertTrue(order.scalePhotos(0).isEmpty());
        assertEquals(Collections.singletonList("/local/scale/line1_a.jpg"), order.scalePhotos(1));
    }
}
