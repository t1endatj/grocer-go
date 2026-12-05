package com.example.grocergo.service;

import com.example.grocergo.model.MarketData.Address;
import com.example.grocergo.model.MarketData.FeePolicy;

/**
 * UC16 — Tính quãng đường lộ trình (Haversine × 1,3) và phí giao hàng.
 */
public final class ShippingCalculator {
    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double ROAD_FACTOR = 1.3;

    private ShippingCalculator() {}

    public static double haversineRoadKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c * ROAD_FACTOR;
    }

    public static int tripDistance(Address address, int stops) {
        return stops == 0 ? 0 : address.tenths + (stops - 1) * 5;
    }

    public static int tripFee(Address address, int stops, FeePolicy fees) {
        int extra = Math.max(0, tripDistance(address, stops) - fees.includedTenths);
        return stops == 0 ? 0 : fees.base + (int) ((extra * (long) fees.perKm + 5) / 10) + (stops - 1) * fees.perStop;
    }
}
