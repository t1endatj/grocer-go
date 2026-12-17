package com.example.grocergo.service;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Kiểm thử đơn vị cho các quy tắc nghiệp vụ của {@link WalletComplaintService}
 * (UC06 đánh giá sao, UC07 thời hạn khiếu nại 2 giờ, UC14 hoàn 100% & ghi âm số dư sạp).
 */
public class WalletComplaintServiceTest {

    @Test
    public void canSubmitComplaint_enforcesTwoHourWindow() {
        long deliveredAt = 1_000_000L;
        long twoHoursMs = WalletComplaintService.COMPLAINT_WINDOW_MS;

        assertFalse(WalletComplaintService.canSubmitComplaint(0L, deliveredAt));
        assertFalse(WalletComplaintService.canSubmitComplaint(deliveredAt, deliveredAt - 1L));
        assertTrue(WalletComplaintService.canSubmitComplaint(deliveredAt, deliveredAt));
        assertTrue(WalletComplaintService.canSubmitComplaint(deliveredAt, deliveredAt + twoHoursMs));
        assertFalse(WalletComplaintService.canSubmitComplaint(deliveredAt, deliveredAt + twoHoursMs + 1L));
    }

    @Test
    public void validateComplaintSubmission_checksWindowReasonPhotosAndAmount() {
        long deliveredAt = 1_000_000L;
        long insideWindow = deliveredAt + 30 * 60_000L;

        assertFalse(WalletComplaintService.validateComplaintSubmission(
            deliveredAt, deliveredAt + WalletComplaintService.COMPLAINT_WINDOW_MS + 100L,
            "Dập nát", Collections.singletonList("/img.jpg"), 30000).isEmpty());

        assertFalse(WalletComplaintService.validateComplaintSubmission(
            deliveredAt, insideWindow, "   ", Collections.singletonList("/img.jpg"), 30000).isEmpty());

        assertFalse(WalletComplaintService.validateComplaintSubmission(
            deliveredAt, insideWindow, "Thiếu món", Collections.emptyList(), 30000).isEmpty());

        assertFalse(WalletComplaintService.validateComplaintSubmission(
            deliveredAt, insideWindow, "Thiếu món", Arrays.asList(" ", ""), 30000).isEmpty());

        assertFalse(WalletComplaintService.validateComplaintSubmission(
            deliveredAt, insideWindow, "Thiếu món", Collections.singletonList("/img.jpg"), 0).isEmpty());

        assertEquals("", WalletComplaintService.validateComplaintSubmission(
            deliveredAt, insideWindow, "Thiếu món", Collections.singletonList("/img.jpg"), 25000));
    }

    @Test
    public void refundAndShopDeduction_supportsFullRefundAndNegativeShopBalance() {
        assertEquals(48000, WalletComplaintService.calculateFullRefundAmount(48000));
        assertEquals(0, WalletComplaintService.calculateFullRefundAmount(-100));

        assertEquals(70000, WalletComplaintService.deductShopBalanceForRefund(100000, 30000));
        // Cho phép số dư gian hàng âm khi số dư hiện tại nhỏ hơn khoản hoàn
        assertEquals(-120000, WalletComplaintService.deductShopBalanceForRefund(30000, 150000));
    }

    @Test
    public void bayesianShopRatingAndDriverRating_followSpecification() {
        // Chưa có đánh giá: (20 + 0) / (5 + 0) = 4.0
        assertEquals(4.0, WalletComplaintService.calculateShopRating(0, 0), 0.0001);
        // 1 đánh giá 1 sao: (20 + 1) / (5 + 1) = 3.5 (không làm sạp mới bị tụt xuống 1.0 ngay)
        assertEquals(3.5, WalletComplaintService.calculateShopRating(1, 1), 0.0001);
        // 2 đánh giá 5 sao: (20 + 10) / (5 + 2) = 30 / 7
        assertEquals(30.0 / 7.0, WalletComplaintService.calculateShopRating(10, 2), 0.0001);

        assertEquals(0.0, WalletComplaintService.calculateDriverRating(0, 0), 0.0001);
        assertEquals(4.5, WalletComplaintService.calculateDriverRating(9, 2), 0.0001);

        assertFalse(WalletComplaintService.isValidStarScore(0));
        assertFalse(WalletComplaintService.isValidStarScore(6));
        assertTrue(WalletComplaintService.isValidStarScore(1));
        assertTrue(WalletComplaintService.isValidStarScore(5));
    }
}
