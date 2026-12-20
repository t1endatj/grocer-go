package com.example.grocergo.service;

/**
 * UC17 — Quyết toán đơn hàng hoàn tất, hoàn tiền thừa so với mức tạm giữ 115% tiền hàng + 100% ship
 * và cộng doanh thu cho gian hàng sau khi trừ hoa hồng.
 */
public final class SettlementService {
    public static final int HOLD_PERCENT = Money.HOLD_PERCENT;

    private SettlementService() {}

    /** Tạm giữ 115% trên tiền hàng + sơ chế (không áp dụng lên phí ship). */
    public static int calculateHoldAmount(int estimatedGoodsAndPrep) {
        return Money.holdGoods(estimatedGoodsAndPrep);
    }

    /** Tạm giữ toàn đơn: ceil(115% × (tiền hàng + sơ chế)) + 100% phí ship (NEW-01). */
    public static int calculateHoldAmount(int estimatedGoodsAndPrep, int deliveryFee) {
        return Money.holdTotal(estimatedGoodsAndPrep, deliveryFee);
    }

    public static int calculateNetPayout(int grossAmount, int commissionPercent) {
        return Money.netPayout(grossAmount, commissionPercent);
    }
}
