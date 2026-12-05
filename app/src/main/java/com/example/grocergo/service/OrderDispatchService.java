package com.example.grocergo.service;

/**
 * UC15 — Phân đơn tự động (lọc cứng, lọc sao, gom điểm dừng tối đa 3 sạp) và gom chuyến.
 */
public final class OrderDispatchService {
    public static final int MAX_STOPS_PER_ORDER = 3;
    public static final double MIN_PREFERRED_RATING = 4.0;
    public static final double MAX_PRICE_RATIO = 1.20;

    private OrderDispatchService() {}
}
