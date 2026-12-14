package com.example.grocergo.service;

/**
 * UC09 — Xử lý đơn con của gian hàng: kiểm tra dung sai cân thực tế (±10%),
 * trần tạm giữ và quy tắc chuyển sạp tối đa 1 lần khi hết hàng.
 */
public final class SubOrderService {
    public static final double WEIGHT_TOLERANCE_RATIO = 0.10;
    public static final int MAX_REASSIGN_COUNT = 1;

    private SubOrderService() {}

    public static boolean isWithinWeightTolerance(int orderedGrams, int actualGrams) {
        int min = (int) Math.round(orderedGrams * (1.0 - WEIGHT_TOLERANCE_RATIO));
        int max = (int) Math.round(orderedGrams * (1.0 + WEIGHT_TOLERANCE_RATIO));
        return actualGrams >= min && actualGrams <= max;
    }
}
