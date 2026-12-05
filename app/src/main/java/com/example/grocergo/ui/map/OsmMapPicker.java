package com.example.grocergo.ui.map;

/**
 * UC03, UC01 — Component chọn tọa độ địa chỉ giao hàng và vị trí sạp trên bản đồ OpenStreetMap.
 */
public final class OsmMapPicker {
    public interface LocationSelectedListener {
        void onLocationSelected(double latitude, double longitude, String addressLabel);
    }

    private OsmMapPicker() {}
}
