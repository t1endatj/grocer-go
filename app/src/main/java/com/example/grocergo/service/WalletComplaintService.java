package com.example.grocergo.service;

import java.util.List;

/**
 * UC04, UC06, UC07, UC14 — Nghiệp vụ hậu mãi, đánh giá sao, kiểm tra thời hạn khiếu nại (2 giờ)
 * và hoàn tiền khiếu nại 100% (cho phép khấu trừ ghi âm vào số dư gian hàng lỗi).
 */
public final class WalletComplaintService {
    public static final long COMPLAINT_WINDOW_MS = 2L * 60L * 60L * 1000L;
    public static final int BAYESIAN_PRIOR_STARS = 20;
    public static final int BAYESIAN_PRIOR_COUNT = 5;

    private WalletComplaintService() {}

    /**
     * Kiểm tra đơn đã hoàn tất còn trong cửa sổ 2 giờ để khách gửi khiếu nại hay không.
     */
    public static boolean canSubmitComplaint(long deliveredAtMillis, long nowMillis) {
        return deliveredAtMillis > 0 && nowMillis >= deliveredAtMillis
            && (nowMillis - deliveredAtMillis) <= COMPLAINT_WINDOW_MS;
    }

    /**
     * Kiểm tra đầy đủ điều kiện nghiệp vụ khi gửi khiếu nại (UC07):
     * còn trong hạn 2 giờ, có lý do hợp lệ, có ít nhất 1 ảnh bằng chứng và giá trị món > 0.
     */
    public static String validateComplaintSubmission(
            long deliveredAtMillis,
            long nowMillis,
            String description,
            List<String> photoRefs,
            int lineAmount) {
        if (!canSubmitComplaint(deliveredAtMillis, nowMillis)) {
            return deliveredAtMillis <= 0
                ? "Đơn hàng chưa có thời điểm giao để mở khiếu nại."
                : "Đã quá thời hạn 2 giờ kể từ khi nhận hàng.";
        }
        if (description == null || description.trim().isEmpty()) {
            return "Vui lòng nhập mô tả vấn đề gặp phải.";
        }
        if (!hasAtLeastOnePhoto(photoRefs)) {
            return "Vui lòng đính kèm ít nhất 1 ảnh minh chứng.";
        }
        if (lineAmount <= 0) {
            return "Món được chọn không có giá trị hợp lệ để hoàn tiền.";
        }
        return "";
    }

    private static boolean hasAtLeastOnePhoto(List<String> photoRefs) {
        if (photoRefs == null || photoRefs.isEmpty()) return false;
        for (String ref : photoRefs) {
            if (ref != null && !ref.trim().isEmpty()) return true;
        }
        return false;
    }

    /**
     * Tính số tiền hoàn 100% giá trị món lỗi (UC14).
     */
    public static int calculateFullRefundAmount(int actualLineTotal) {
        return Math.max(0, actualLineTotal);
    }

    /**
     * Tính số dư gian hàng sau khi khấu trừ tiền hoàn (cho phép ghi âm để trừ vào đơn kế tiếp).
     */
    public static int deductShopBalanceForRefund(int currentShopBalance, int refundAmount) {
        return currentShopBalance - Math.max(0, refundAmount);
    }

    /**
     * Công thức điểm sao gian hàng (UC06): (20 + tổng sao nhận được) / (5 + số lượt đánh giá).
     */
    public static double calculateShopRating(int receivedStarsSum, int ratingCount) {
        int safeStars = Math.max(0, receivedStarsSum);
        int safeCount = Math.max(0, ratingCount);
        return (double) (BAYESIAN_PRIOR_STARS + safeStars) / (BAYESIAN_PRIOR_COUNT + safeCount);
    }

    /**
     * Tính điểm sao trung bình của tài xế (UC06).
     */
    public static double calculateDriverRating(int receivedStarsSum, int ratingCount) {
        if (ratingCount <= 0) return 0.0;
        return (double) Math.max(0, receivedStarsSum) / ratingCount;
    }

    /**
     * Kiểm tra điểm sao hợp lệ (1–5 sao).
     */
    public static boolean isValidStarScore(int stars) {
        return stars >= 1 && stars <= 5;
    }
}
