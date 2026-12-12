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
        return haversineKm(lat1,lng1,lat2,lng2)*ROAD_FACTOR;
    }

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_RADIUS_KM*2*Math.asin(Math.sqrt(Math.min(1,a)));
    }

    public static int roadDistanceTenths(double distanceKm) {
        return (int)Math.round(distanceKm*(ROAD_FACTOR*10));
    }

    public static int tripDistance(Address address, int stops) {
        return stops == 0 ? 0 : address.tenths + (stops - 1) * 5;
    }

    public static int tripFee(Address address, int stops, FeePolicy fees) {
        return feeAtDistance(tripDistance(address,stops),stops,fees);
    }

    public static int feeAtDistance(int distance,int stops,FeePolicy fees) {
        int extra = Math.max(0, distance - fees.includedTenths);
        return stops == 0 ? 0 : fees.base + (int) ((extra * (long) fees.perKm + 5) / 10) + (stops - 1) * fees.perStop;
    }
}
