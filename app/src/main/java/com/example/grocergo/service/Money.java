package com.example.grocergo.service;

/**
 * Nguồn duy nhất cho mọi phép làm tròn tiền trong GrocerGo (NEW-09 / TC-23):
 * tạm giữ 115% làm tròn lên (chỉ áp dụng tiền hàng + sơ chế, ship giữ 100%),
 * hoa hồng làm tròn half-up, thành tiền theo cân làm tròn half-up, phí giao hàng theo 0,1 km.
 */
public final class Money {
    public static final int HOLD_PERCENT = 115;

    private Money() {}

    /** Tạm giữ 115% tiền hàng + sơ chế, làm tròn lên tới đồng. */
    public static int holdGoods(int goodsAndPrep) {
        if (goodsAndPrep <= 0) return 0;
        return (int) ((goodsAndPrep * (long) HOLD_PERCENT + 99) / 100);
    }

    /** Tạm giữ toàn đơn theo Spec #1: ceil(115% × (tiền hàng + sơ chế)) + 100% phí ship. */
    public static int holdTotal(int goodsAndPrep, int deliveryFee) {
        return holdGoods(goodsAndPrep) + Math.max(0, deliveryFee);
    }

    /** Hoa hồng làm tròn half-up tới đồng. */
    public static int commission(int grossAmount, int commissionPercent) {
        if (grossAmount <= 0 || commissionPercent <= 0) return 0;
        return (int) ((grossAmount * (long) commissionPercent + 50) / 100);
    }

    /** Doanh thu thực nhận của sạp sau khi trừ hoa hồng (không âm). */
    public static int netPayout(int grossAmount, int commissionPercent) {
        if (grossAmount <= 0) return 0;
        return Math.max(0, grossAmount - commission(grossAmount, commissionPercent));
    }

    /** Thành tiền món bán theo cân (gram) làm tròn half-up tới đồng. */
    public static int weightPrice(int unitPrice, int amountGrams, int basisGrams) {
        if (unitPrice <= 0 || amountGrams <= 0 || basisGrams <= 0) return 0;
        return (int) ((unitPrice * (long) amountGrams + basisGrams / 2) / basisGrams);
    }

    /** Phí giao hàng theo quãng đường tính bằng 0,1 km (tenths) và số điểm dừng. */
    public static int shippingFee(
            int distanceTenths,
            int stops,
            int base,
            int includedTenths,
            int perKm,
            int perStop) {
        if (stops <= 0) return 0;
        int extra = Math.max(0, distanceTenths - includedTenths);
        return base + (int) ((extra * (long) perKm + 5) / 10) + (stops - 1) * perStop;
    }
}
