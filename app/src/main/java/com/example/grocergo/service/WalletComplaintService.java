package com.example.grocergo.service;

/**
 * UC04, UC07, UC14 — Nghiệp vụ nạp tiền ví nội bộ, kiểm tra thời hạn khiếu nại (2 giờ)
 * và hoàn tiền khiếu nại 100% (khấu trừ vào số dư gian hàng lỗi).
 */
public final class WalletComplaintService {
    public static final long COMPLAINT_WINDOW_MS = 2L * 60L * 60L * 1000L;

    private WalletComplaintService() {}

    public static boolean canSubmitComplaint(long deliveredAtMillis, long nowMillis) {
        return deliveredAtMillis > 0 && nowMillis >= deliveredAtMillis
            && (nowMillis - deliveredAtMillis) <= COMPLAINT_WINDOW_MS;
    }
}
