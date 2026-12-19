package com.example.grocergo.service;

/**
 * UC17 — Quyết toán đơn hàng hoàn tất, hoàn tiền thừa so với mức tạm giữ 115%
 * và cộng doanh thu cho gian hàng sau khi trừ hoa hồng.
 */
public final class SettlementService {
    public static final int HOLD_PERCENT = 115;

    private SettlementService() {}

    public static int calculateHoldAmount(int estimatedTotal) {
        return (int) ((estimatedTotal * (long) HOLD_PERCENT + 99) / 100);
    }

    public static int calculateNetPayout(int grossAmount, int commissionPercent) {
        int commission = (int) ((grossAmount * (long) commissionPercent + 50) / 100);
        return Math.max(0, grossAmount - commission);
    }
}
